package com.claimbridge.policycore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.claimbridge.claim.Policy;
import com.claimbridge.claim.PolicyStatus;
import java.time.LocalDate;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import org.junit.jupiter.api.Test;

class PolicyCoreMapperTest {

    private final PolicyCoreMapper mapper = new PolicyCoreMapper();

    @Test
    void mapsAllFields() {
        com.claimbridge.policycore.soap.Policy soap = soapPolicy(com.claimbridge.policycore.soap.PolicyStatus.CANCELLED, "2025-12-31");

        assertThat(mapper.toPolicy(soap)).isEqualTo(new Policy("POL-12345678", "Erika Mustermann", "Hausrat",
                PolicyStatus.CANCELLED, LocalDate.of(2020, 1, 1), LocalDate.of(2025, 12, 31)));
    }

    @Test
    void openEndedCoverageHasNoEndDate() {
        Policy policy = mapper.toPolicy(soapPolicy(com.claimbridge.policycore.soap.PolicyStatus.ACTIVE, null));

        assertThat(policy.status()).isEqualTo(PolicyStatus.ACTIVE);
        assertThat(policy.coverageEnd()).isNull();
    }

    @Test
    void unknownStatusIsRejectedAsUnexpectedData() {
        assertThatThrownBy(() -> mapper.toPolicy(soapPolicy(null, null)))
                .isInstanceOf(UnexpectedPolicyDataException.class)
                .hasMessageContaining("status");
    }

    @Test
    void missingCoverageStartIsRejectedAsUnexpectedData() {
        var soap = soapPolicy(com.claimbridge.policycore.soap.PolicyStatus.ACTIVE, null);
        soap.setCoverageStart(null);

        assertThatThrownBy(() -> mapper.toPolicy(soap))
                .isInstanceOf(UnexpectedPolicyDataException.class)
                .hasMessageContaining("coverageStart");
    }

    private static com.claimbridge.policycore.soap.Policy soapPolicy(com.claimbridge.policycore.soap.PolicyStatus status, String end) {
        var soap = new com.claimbridge.policycore.soap.Policy();
        soap.setPolicyNumber("POL-12345678");
        soap.setHolderName("Erika Mustermann");
        soap.setProduct("Hausrat");
        soap.setStatus(status);
        soap.setCoverageStart(date("2020-01-01"));
        soap.setCoverageEnd(end == null ? null : date(end));
        return soap;
    }

    private static XMLGregorianCalendar date(String isoDate) {
        return DatatypeFactory.newDefaultInstance().newXMLGregorianCalendar(isoDate);
    }
}
