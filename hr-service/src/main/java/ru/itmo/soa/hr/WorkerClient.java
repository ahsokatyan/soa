package ru.itmo.soa.hr;

import org.springframework.stereotype.Component;
import javax.net.ssl.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import java.util.logging.*;
import ru.itmo.soa.common.*;
import ru.itmo.soa.common.Models.*;

@Component
public class WorkerClient {
    private final HttpClient client;
    private final URI configuredWorker;
    private final URI muleWorker;
    private final String token, workerService;
    private final ConsulClient consul;
    public WorkerClient(TrustManagerFactory trust) {
        String agent = Settings.get("CONSUL_URL", "");
        consul = agent.isBlank() ? null : new ConsulClient(agent);
        workerService = Settings.get("WORKER_SERVICE_NAME", "worker-service");
        configuredWorker = URI.create(Settings.get("WORKER_URL","https://localhost:8443/workers/api").replaceAll("/+$",""));
        if(!"https".equalsIgnoreCase(configuredWorker.getScheme()) || configuredWorker.getHost() == null)
            throw new IllegalStateException("Worker URL must use HTTPS");
        muleWorker = URI.create(Settings.get("MULE_WORKER_BRIDGE_URL", "http://127.0.0.1:8501/worker").replaceAll("/+$", ""));
        if (!"http".equals(muleWorker.getScheme()) || !"127.0.0.1".equals(muleWorker.getHost())
            || muleWorker.getUserInfo() != null || muleWorker.getQuery() != null || muleWorker.getFragment() != null) {
            throw new IllegalStateException("SOA_MULE_WORKER_BRIDGE_URL must use loopback HTTP");
        }
        token=Settings.get("INTERNAL_TOKEN","");
        if(token.isBlank()) throw new IllegalStateException("SOA_INTERNAL_TOKEN is required");
        try {
            var ssl=SSLContext.getInstance("TLS"); ssl.init(null,trust.getTrustManagers(),null);
            client=HttpClient.newBuilder().sslContext(ssl).connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
        } catch(Exception e) { throw new IllegalStateException("Cannot initialize Worker TLS truststore",e); }
    }
    /** Public API forwarding uses the same verified TLS connection, without the internal token. */
    public HttpResponse<byte[]> forward(String method,String path,String query,Map<String,String> headers,byte[] body) {
        if(!path.matches("/workers(?:/[^/;.%\\\\]+|/salary/(?:sum|count-less-than|unique))?"))
            throw ApiException.missing("Ресурс не найден");
        try {
            var request=HttpRequest.newBuilder(URI.create(workerBase() + path + (query == null ? "" : "?" + query)))
                .timeout(Duration.ofSeconds(12));
            headers.forEach(request::header);
            return client.send(request.method(method,body.length == 0 ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body)).build(),HttpResponse.BodyHandlers.ofByteArray());
        } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw upstream(); }
        catch(IOException e) { Logger.getLogger(WorkerClient.class.getName()).log(Level.WARNING,"Worker proxy unavailable",e); throw upstream(); }
    }

    public String publicLocation(String location, String contextPath, URI upstream) {
        URI resolved=upstream.resolve(location);
        String prefix=upstream.getPath() + "/";
        if(!java.util.Objects.equals(upstream.getScheme(),resolved.getScheme())
            || !java.util.Objects.equals(upstream.getRawAuthority(),resolved.getRawAuthority())
            || !resolved.getPath().startsWith(prefix)) throw upstream();
        return contextPath + "/api/workers/" + resolved.getRawPath().substring(prefix.length())
            + (resolved.getRawQuery() == null ? "" : "?" + resolved.getRawQuery());
    }
    public <T> T post(String path,Class<T> type,String root) {
        try {
            var request=HttpRequest.newBuilder(URI.create(muleWorker + path)).timeout(Duration.ofSeconds(10)).header("Accept","application/xml")
                .header("X-Internal-Token",token).POST(HttpRequest.BodyPublishers.noBody()).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofByteArray());
            String contentType=response.headers().firstValue("Content-Type").orElse("");
            if(!contentType.toLowerCase().startsWith("application/xml")) throw upstream();
            if(response.statusCode() >= 200 && response.statusCode() < 300) return Xml.read(response.body(),type,root);
            if(response.statusCode() == 400 || response.statusCode() == 404 || response.statusCode() == 409 || response.statusCode() == 422) {
                var error=Xml.read(response.body(),ErrorBody.class,"error");
                throw new ApiException(response.statusCode(),error.code,error.message,error.violations);
            }
            throw upstream();
        } catch(InterruptedException e) { Thread.currentThread().interrupt(); throw upstream(); }
        catch(IOException e) { Logger.getLogger(WorkerClient.class.getName()).log(Level.WARNING,"Mule Worker route unavailable",e); throw upstream(); }
        catch(ApiException e) { if(e.code.equals("MALFORMED_XML")) throw upstream(); throw e; }
    }

    private URI workerBase() throws IOException, InterruptedException {
        return consul == null ? configuredWorker : consul.discover(workerService).orElseThrow(this::upstream);
    }

    private ApiException upstream() { return new ApiException(502,"WORKER_SERVICE_UNAVAILABLE","Worker-сервис недоступен или вернул некорректный ответ"); }
}
