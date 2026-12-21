package com.bagsgraphics.hmd.ticket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Background jobs: auto-close (FR17) hourly, photo retention (NFR8) daily. */
// Scheduled jobs and start-up work must run even when the app starts lazily (render profile).
@Lazy(false)
@Component
public class TicketJobs {

    private static final Logger log = LoggerFactory.getLogger(TicketJobs.class);

    private final TicketService tickets;

    public TicketJobs(TicketService tickets) {
        this.tickets = tickets;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT2M")
    public void autoClose() {
        int n = tickets.autoCloseFixed();
        if (n > 0) log.info("Auto-closed {} fixed tickets", n);
    }

    @Scheduled(cron = "0 30 2 * * *")
    public void photoRetention() {
        int n = tickets.deleteOldPhotos();
        if (n > 0) log.info("Deleted {} ticket photos past retention", n);
        int u = tickets.deleteUnattachedUploads();
        if (u > 0) log.info("Deleted {} unattached uploads", u);
        int a = tickets.purgeOldAiExcerpts();
        if (a > 0) log.info("Cleared {} old AI input excerpts", a);
    }
}
