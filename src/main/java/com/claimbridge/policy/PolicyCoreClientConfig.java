package com.claimbridge.policy;

import com.claimbridge.policy.soap.PolicyPort;
import org.apache.camel.component.cxf.common.DataFormat;
import org.apache.camel.component.cxf.jaxws.CxfEndpoint;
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
        return endpoint;
    }
}
