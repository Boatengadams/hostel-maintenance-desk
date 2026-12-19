package com.bagsgraphics.hmd.file;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    long countByOwnerIdAndCreatedAtAfter(UUID ownerId, java.time.Instant after);
}
