package com.capstone.fraudcase;

import com.capstone.fraudcase.tools.EvidenceTools;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** T11: repeated tool calls with the same synthetic reference return the same result. */
@SpringBootTest
@ActiveProfiles("test")
class EvidenceToolsTest {

    @Autowired
    EvidenceTools tools;

    @Test
    void t11_sameReference_sameResult_forFixturesAndHashDerivedReferences() {
        for (String customer : new String[]{"CUST-9F2A", "CUST-ZZ99"}) {
            assertThat(tools.getCustomerRiskSignals(customer)).isEqualTo(tools.getCustomerRiskSignals(customer));
            assertThat(tools.getPriorDisputes(customer)).isEqualTo(tools.getPriorDisputes(customer));
            assertThat(tools.checkDeviceAndGeoSignals(customer, "TXN-999"))
                    .isEqualTo(tools.checkDeviceAndGeoSignals(customer, "TXN-999"));
        }
        assertThat(tools.getTransactionDetails("C1", "TXN-801")).isEqualTo(tools.getTransactionDetails("C2",
                "TXN-801"));
        assertThat(tools.getMerchantRiskSignals("MRC-NEW-01")).isEqualTo(tools.getMerchantRiskSignals("MRC-NEW-01"));
    }

    @Test
    void unavailableTransaction_isReportedAsNotFound() {
        assertThat(tools.getTransactionDetails("C1", "TXN-404").found()).isFalse();
    }

    @Test
    void unmaskedOrMalformedReferences_areRejected() {
        assertThatThrownBy(() -> tools.getCustomerRiskSignals("john.smith@example.com"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tools.getTransactionDetails("C1", "4111111111111111"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void duplicateFingerprint_isStableWithinTenMinuteWindow() {
        Instant t = Instant.parse("2026-12-10T14:21:10Z");
        assertThat(EvidenceTools.fingerprint("MRC-GROC-07", new BigDecimal("54.20"), "GBP", t))
                .isEqualTo(EvidenceTools.fingerprint("MRC-GROC-07", new BigDecimal("54.2"), "GBP",
                        t.plusSeconds(55)));
    }
}
