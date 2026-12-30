package com.claimbridge.policycore;

import com.claimbridge.claim.Policy;
import com.claimbridge.claim.PolicyStatus;
import java.time.LocalDate;
import javax.xml.datatype.XMLGregorianCalendar;
import org.springframework.stereotype.Component;

@Component
public class PolicyCoreMapper {

    public Policy toPolicy(com.claimbridge.policycore.soap.Policy soap) {
        if (soap.getStatus() == null) {
            throw new UnexpectedPolicyDataException(soap.getPolicyNumber(), "status");
        }
        if (soap.getCoverageStart() == null) {
            throw new UnexpectedPolicyDataException(soap.getPolicyNumber(), "coverageStart");
        }
        return new Policy(
                soap.getPolicyNumber(),
                soap.getHolderName(),
                soap.getProduct(),
                PolicyStatus.valueOf(soap.getStatus().name()),
                toLocalDate(soap.getCoverageStart()),
                toLocalDate(soap.getCoverageEnd()));
    }

    private static LocalDate toLocalDate(XMLGregorianCalendar date) {
        return date == null ? null : LocalDate.of(date.getYear(), date.getMonth(), date.getDay());
    }
}
