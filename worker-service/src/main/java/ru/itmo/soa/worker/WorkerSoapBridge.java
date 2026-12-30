package ru.itmo.soa.worker;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.xml.ws.BindingProvider;
import jakarta.xml.ws.Service;
import jakarta.xml.ws.WebServiceException;
import java.io.Closeable;
import java.io.IOException;
import java.net.URI;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.xml.namespace.QName;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.common.Settings;
import ru.itmo.soa.soap.ServiceFault;
import ru.itmo.soa.soap.WorkerSoapPort;

@ApplicationScoped
public class WorkerSoapBridge {
    private static final Logger LOG = Logger.getLogger(WorkerSoapBridge.class.getName());
    private static final QName SERVICE = new QName(WorkerSoapPort.NAMESPACE, "WorkerSoapService");
    private static final QName PORT = new QName(WorkerSoapPort.NAMESPACE, "WorkerSoapPort");

    @Resource(lookup = "java:comp/DefaultManagedExecutorService")
    ManagedExecutorService requests;

    private Service worker;
    private String address;

    @PostConstruct
    void configure() {
        var wsdl = WorkerSoapBridge.class.getResource("/soap/worker.wsdl");
        if (wsdl == null) {
            throw new IllegalStateException("Missing the Worker SOAP contract");
        }
        worker = Service.create(wsdl, SERVICE);
        URI bridge = URI.create(Settings.get("MULE_WORKER_BRIDGE_URL", "http://127.0.0.1:8501/soap/worker"));
        boolean localHttp = "http".equals(bridge.getScheme())
            && bridge.getHost() != null && Set.of("127.0.0.1", "localhost", "[::1]").contains(bridge.getHost());
        if (bridge.getHost() == null || bridge.getUserInfo() != null || bridge.getFragment() != null
            || !(localHttp || "https".equals(bridge.getScheme()))) {
            throw new IllegalStateException("SOA_MULE_WORKER_BRIDGE_URL must use loopback HTTP or HTTPS");
        }
        address = bridge.toString();
    }

    @FunctionalInterface
    interface Operation<T> {
        T invoke(WorkerSoapPort port) throws ServiceFault;
    }

    <T> CompletionStage<T> call(Operation<T> operation) {
        // Release Payara's HTTP thread while Mule calls the SOAP endpoint on the same server.
        return CompletableFuture.supplyAsync(() -> invoke(operation), requests);
    }

    private <T> T invoke(Operation<T> operation) {
        WorkerSoapPort port = null;
        try {
            port = newPort();
            return operation.invoke(port);
        } catch (ServiceFault fault) {
            throw fault.toApiException();
        } catch (WebServiceException failure) {
            LOG.log(Level.WARNING, "The Mule Worker SOAP route failed", failure);
            throw new ApiException(503, "SERVICE_UNAVAILABLE", "Не удалось вызвать Worker через Mule ESB");
        } finally {
            if (port instanceof Closeable client) {
                try {
                    client.close();
                } catch (IOException failure) {
                    LOG.log(Level.FINE, "Could not close the Worker SOAP proxy", failure);
                }
            }
        }
    }

    private synchronized WorkerSoapPort newPort() {
        // The JAX-WS proxy request context is private to each call.
        WorkerSoapPort port = worker.getPort(PORT, WorkerSoapPort.class);
        var context = ((BindingProvider) port).getRequestContext();
        context.put(BindingProvider.ENDPOINT_ADDRESS_PROPERTY, address);
        context.put("com.sun.xml.ws.connect.timeout", 2000);
        context.put("com.sun.xml.ws.request.timeout", 7000);
        return port;
    }
}
