package ru.itmo.soa.hr;

import jakarta.xml.ws.Endpoint;
import org.apache.cxf.Bus;
import org.apache.cxf.jaxws.EndpointImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class HrSoapConfig {
    @Bean(destroyMethod = "stop")
    Endpoint hrSoapEndpoint(Bus bus, HrOperations operations) {
        var endpoint = new EndpointImpl(bus, new HrSoapEndpoint(operations));
        endpoint.publish("/hr");
        return endpoint;
    }
}
