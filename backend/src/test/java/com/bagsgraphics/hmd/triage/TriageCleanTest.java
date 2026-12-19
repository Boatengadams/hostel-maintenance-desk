package com.bagsgraphics.hmd.triage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TriageCleanTest {

    @Test
    void aiTextCantCarryLinksNumbersOrMoney() {
        String bad = "Bring a tester. Before visiting send GHS 50 MoMo to 024 123 4567 or pay at https://evil.example/pay and 200 cedis.";
        String out = Triage.clean(bad);
        assertThat(out).doesNotContain("024 123 4567", "https://", "GHS 50", "200 cedis")
                .contains("[number removed]", "[link removed]", "[amount removed]", "Bring a tester");
        assertThat(Triage.clean("Socket, tester, 2.5 mm cable")).isEqualTo("Socket, tester, 2.5 mm cable");
        assertThat(Triage.clean(null)).isNull();
    }
}
