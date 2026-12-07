package ru.itmo.soa.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/** Consul agent registration and discovery of healthy Worker instances. */
public final class ConsulClient {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final URI agent;

    public ConsulClient(String agentUrl) {
        agent = URI.create(agentUrl);
        if (agent.getHost() == null || !("http".equals(agent.getScheme()) || "https".equals(agent.getScheme()))) {
            throw new IllegalArgumentException("Consul agent URL must use HTTP or HTTPS");
        }
    }

    public void register(String service, String id, URI worker) throws IOException, InterruptedException {
        var registration = Map.of("Name", name(service), "ID", name(id), "Address", worker.getHost(),
            "Port", worker.getPort(), "Meta", Map.of("path", worker.getPath()),
            "Check", Map.of("CheckID", checkId(id), "TTL", "20s", "DeregisterCriticalServiceAfter", "1m"));
        requireSuccess(put("/v1/agent/service/register?replace-existing-checks=true",
            HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(registration)), true));
    }

    public void deregister(String id) throws IOException, InterruptedException {
        requireSuccess(put("/v1/agent/service/deregister/" + name(id), HttpRequest.BodyPublishers.noBody(), false));
    }

    public boolean reportHealth(String id, boolean ready) throws IOException, InterruptedException {
        String status = ready ? "pass" : "fail";
        var response = put("/v1/agent/check/" + status + "/" + checkId(id), HttpRequest.BodyPublishers.noBody(), false);
        if (response.statusCode() == 404) {
            return false;
        }
        requireSuccess(response);
        return true;
    }

    public Optional<URI> discover(String service) throws IOException, InterruptedException {
        var response = http.send(request("/v1/health/service/" + name(service) + "?passing=true").GET().build(),
            HttpResponse.BodyHandlers.ofInputStream());
        try (var body = response.body()) {
            requireSuccess(response);
            for (var entry : JSON.readTree(body)) {
                var instance = entry.path("Service");
                String address = instance.path("Address").asText();
                int port = instance.path("Port").asInt();
                String path = instance.path("Meta").path("path").asText();
                if (!address.isBlank() && port > 0 && port <= 65535 && path.startsWith("/") && !path.endsWith("/")) {
                    try {
                        URI worker = new URI("https", null, address, port, path, null, null);
                        return Optional.of(worker);
                    } catch (URISyntaxException ignored) {
                        // Continue with the next healthy instance if this address is unusable.
                    }
                }
            }
            return Optional.empty();
        }
    }

    private HttpResponse<Void> put(String path, HttpRequest.BodyPublisher body, boolean json)
        throws IOException, InterruptedException {
        var request = request(path).PUT(body);
        if (json) {
            request.header("Content-Type", "application/json");
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.discarding());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(agent.resolve(path)).timeout(Duration.ofSeconds(3));
    }

    private static String checkId(String id) {
        return "service:" + name(id);
    }

    private static String name(String value) {
        if (!value.matches("[a-zA-Z0-9_.-]+")) {
            throw new IllegalArgumentException("Invalid Consul service name or ID");
        }
        return value;
    }

    private static void requireSuccess(HttpResponse<?> response) throws IOException {
        if (response.statusCode() != 200) {
            throw new IOException("Consul returned HTTP " + response.statusCode());
        }
    }
}
