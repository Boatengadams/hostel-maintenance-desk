package com.bagsgraphics.hmd.fault;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.bagsgraphics.hmd.file.FileInUseCheck;

/** A fault's catalogue photo can't be deleted as a loose upload. */
@Component
class FaultPhotoInUse implements FileInUseCheck {

    private final JdbcTemplate jdbc;

    FaultPhotoInUse(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> inUse(UUID fileId) {
        Boolean used = jdbc.queryForObject("select exists (select 1 from fault_types where photo_file_id = ?)", Boolean.class, fileId);
        return Boolean.TRUE.equals(used) ? Optional.of("This photo is used in the fault list.") : Optional.empty();
    }
}
