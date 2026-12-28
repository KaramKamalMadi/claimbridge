package com.claimbridge;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

@TestConfiguration(proxyBeanMethods = false)
public class PolicyCoreMockConfiguration {

    @Bean
    GenericContainer<?> policyCoreMock() {
        return new GenericContainer<>("wiremock/wiremock:3.13.3")
                .withExposedPorts(8080)
                .withCopyFileToContainer(MountableFile.forHostPath("wiremock/policycore"), "/home/wiremock")
                .waitingFor(Wait.forHttp("/__admin/health"));
    }

    @Bean
    DynamicPropertyRegistrar policyCoreUrl(GenericContainer<?> policyCoreMock) {
        return registry -> registry.add("claimbridge.policycore.url",
                () -> "http://" + policyCoreMock.getHost() + ":" + policyCoreMock.getMappedPort(8080) + "/policycore");
    }
}
