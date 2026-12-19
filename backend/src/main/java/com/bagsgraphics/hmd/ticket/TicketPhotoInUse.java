package com.bagsgraphics.hmd.ticket;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.bagsgraphics.hmd.file.FileInUseCheck;

/** A photo attached to a report is evidence for the manager and artisan: its uploader can't delete it. */
@Component
class TicketPhotoInUse implements FileInUseCheck {

    private final JdbcTemplate jdbc;

    TicketPhotoInUse(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> inUse(UUID fileId) {
        Boolean used = jdbc.queryForObject("select exists (select 1 from ticket_photos where file_id = ?)", Boolean.class, fileId);
        return Boolean.TRUE.equals(used) ? Optional.of("This photo is part of a fault report and can't be deleted.") : Optional.empty();
    }
}
