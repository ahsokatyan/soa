package ru.itmo.soa.hr;

import jakarta.annotation.PreDestroy;
import jakarta.xml.ws.WebServiceException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.net.ssl.TrustManagerFactory;
import org.apache.cxf.Bus;
import org.apache.cxf.configuration.jsse.TLSClientParameters;
import org.apache.cxf.endpoint.Client;
import org.apache.cxf.frontend.ClientProxy;
import org.apache.cxf.jaxws.JaxWsProxyFactoryBean;
import org.apache.cxf.transport.http.HTTPConduit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import ru.itmo.soa.common.ApiException;
import ru.itmo.soa.soap.HrSoapPort;
import ru.itmo.soa.soap.ServiceFault;

@Component
public class HrSoapClient {
    private static final Logger LOG = Logger.getLogger(HrSoapClient.class.getName());
    private final HrSoapPort port;
    private final Client client;

    public HrSoapClient(Bus bus, TrustManagerFactory trust, @Value("${server.port}") int portNumber,
                        @Value("${cxf.path}") String soapPath) {
        var factory = new JaxWsProxyFactoryBean();
        factory.setBus(bus);
        factory.setServiceClass(HrSoapPort.class);
        factory.setAddress("https://localhost:" + portNumber + soapPath + "/hr");
        port = (HrSoapPort) factory.create();
        client = ClientProxy.getClient(port);
        var conduit = (HTTPConduit) client.getConduit();
        var tls = new TLSClientParameters();
        tls.setTrustManagers(trust.getTrustManagers());
        conduit.setTlsClientParameters(tls);
        conduit.getClient().setConnectionTimeout(2000);
        conduit.getClient().setReceiveTimeout(12000);
        // The conduit configuration is fixed and the proxy context belongs to each caller.
        client.setThreadLocalRequestContext(true);
    }

    @FunctionalInterface
    interface Operation<T> {
        T invoke(HrSoapPort port) throws ServiceFault;
    }

    <T> T call(Operation<T> operation) {
        try {
            return operation.invoke(port);
        } catch (ServiceFault fault) {
            throw fault.toApiException();
        } catch (WebServiceException failure) {
            LOG.log(Level.WARNING, "HR SOAP endpoint unavailable", failure);
            throw new ApiException(503, "SERVICE_UNAVAILABLE", "SOAP-сервис HR недоступен");
        }
    }

    @PreDestroy
    void close() {
        client.destroy();
    }
}
