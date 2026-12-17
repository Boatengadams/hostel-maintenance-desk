package com.bagsgraphics.hmd.ticket;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** The ticket state machine (docs/03-system-design.md §6.2). */
public enum TicketStatus {
    OPEN, BOOKED, ON_THE_WAY, IN_PROGRESS, FIXED, CLOSED, CANCELLED;

    private static final Map<TicketStatus, Set<TicketStatus>> NEXT = Map.of(
            OPEN, EnumSet.of(BOOKED, CANCELLED),
            BOOKED, EnumSet.of(BOOKED, ON_THE_WAY, IN_PROGRESS, OPEN),
            ON_THE_WAY, EnumSet.of(IN_PROGRESS, OPEN),
            IN_PROGRESS, EnumSet.of(FIXED),
            FIXED, EnumSet.of(CLOSED, OPEN),
            CLOSED, EnumSet.noneOf(TicketStatus.class),
            CANCELLED, EnumSet.noneOf(TicketStatus.class));

    public boolean canMoveTo(TicketStatus next) {
        return NEXT.get(this).contains(next);
    }

    /** Still needs work: counts towards "overdue". */
    public boolean isActive() {
        return this == OPEN || this == BOOKED || this == ON_THE_WAY || this == IN_PROGRESS;
    }
}
