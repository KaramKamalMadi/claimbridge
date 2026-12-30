package com.claimbridge.policycore;

import com.claimbridge.policycore.soap.PolicyPort;
import org.apache.camel.component.cxf.common.DataFormat;
import org.apache.camel.component.cxf.jaxws.CxfConfigurer;
import org.apache.camel.component.cxf.jaxws.CxfEndpoint;
import org.apache.cxf.endpoint.Client;
import org.apache.cxf.endpoint.Server;
import org.apache.cxf.frontend.AbstractWSDLBasedEndpointFactory;
import org.apache.cxf.transport.http.HTTPConduit;
import org.apache.cxf.transports.http.configuration.HTTPClientPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PolicyCoreClientConfig {

    @Bean
    CxfEndpoint policyCore(PolicyCoreProperties properties) {
        CxfEndpoint endpoint = new CxfEndpoint();
        endpoint.setAddress(properties.url());
        endpoint.setServiceClass(PolicyPort.class);
        endpoint.setWsdlURL("classpath:wsdl/policycore.wsdl");
        endpoint.setDataFormat(DataFormat.POJO);
        endpoint.setDefaultOperationName("GetPolicy");
        endpoint.setCxfConfigurer(new TimeoutConfigurer(properties.timeout().toMillis()));
        return endpoint;
    }

    private record TimeoutConfigurer(long timeoutMillis) implements CxfConfigurer {

        @Override
        public void configure(AbstractWSDLBasedEndpointFactory factoryBean) {
        }

        @Override
        public void configureClient(Client client) {
            HTTPClientPolicy policy = new HTTPClientPolicy();
            policy.setConnectionTimeout(timeoutMillis);
            policy.setReceiveTimeout(timeoutMillis);
            ((HTTPConduit) client.getConduit()).setClient(policy);
        }

        @Override
        public void configureServer(Server server) {
        }
    }
}
