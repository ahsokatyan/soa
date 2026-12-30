package ru.itmo.soa.hr;

import jakarta.xml.ws.Endpoint;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import javax.net.ssl.TrustManagerFactory;
import org.apache.cxf.Bus;
import org.apache.cxf.jaxws.EndpointImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ru.itmo.soa.common.Settings;

@Configuration(proxyBeanMethods = false)
public class HrSoapConfig {
    @Bean
    TrustManagerFactory upstreamTrust() throws Exception {
        var store = KeyStore.getInstance("PKCS12");
        var truststore = Path.of(Settings.get("TRUSTSTORE", ".runtime/certs/truststore.p12"));
        try (var input = Files.newInputStream(truststore)) {
            store.load(input, Settings.get("STORE_PASSWORD", "local-lab-password").toCharArray());
        }
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(store);
        return trust;
    }

    @Bean(destroyMethod = "stop")
    Endpoint hrSoapEndpoint(Bus bus, HrOperations operations) {
        var endpoint = new EndpointImpl(bus, new HrSoapEndpoint(operations));
        endpoint.publish("/hr");
        return endpoint;
    }
}
