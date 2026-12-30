package com.claimbridge.policycore;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.cxf.version.Version;
import org.junit.jupiter.api.Test;

class CodegenVersionTest {

    @Test
    void soapClientIsGeneratedWithTheCxfVersionCamelRunsOn() {
        assertThat(System.getProperty("cxf.codegen.version")).isEqualTo(Version.getCurrentVersion());
    }
}
