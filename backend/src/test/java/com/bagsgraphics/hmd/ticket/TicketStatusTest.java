package com.bagsgraphics.hmd.ticket;

import static com.bagsgraphics.hmd.ticket.TicketStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TicketStatusTest {

    @Test
    void stateMachineMatchesTheDesign() {
        assertThat(OPEN.canMoveTo(BOOKED)).isTrue();
        assertThat(OPEN.canMoveTo(CANCELLED)).isTrue();
        assertThat(OPEN.canMoveTo(FIXED)).isFalse();
        assertThat(BOOKED.canMoveTo(BOOKED)).isTrue();          // reschedule
        assertThat(BOOKED.canMoveTo(ON_THE_WAY)).isTrue();
        assertThat(BOOKED.canMoveTo(IN_PROGRESS)).isTrue();
        assertThat(BOOKED.canMoveTo(OPEN)).isTrue();            // can't attend
        assertThat(BOOKED.canMoveTo(CANCELLED)).isFalse();
        assertThat(ON_THE_WAY.canMoveTo(OPEN)).isTrue();
        assertThat(IN_PROGRESS.canMoveTo(FIXED)).isTrue();
        assertThat(IN_PROGRESS.canMoveTo(OPEN)).isFalse();
        assertThat(FIXED.canMoveTo(CLOSED)).isTrue();
        assertThat(FIXED.canMoveTo(OPEN)).isTrue();             // reopen
        for (TicketStatus s : values()) {
            assertThat(CLOSED.canMoveTo(s)).isFalse();
            assertThat(CANCELLED.canMoveTo(s)).isFalse();
        }
        assertThat(OPEN.isActive()).isTrue();
        assertThat(FIXED.isActive()).isFalse();
    }
}
