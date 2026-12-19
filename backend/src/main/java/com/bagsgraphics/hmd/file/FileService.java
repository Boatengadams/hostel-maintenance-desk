package com.bagsgraphics.hmd.file;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.audit.AuditService;

/**
 * Stored files. Photo uploads were removed on 19 Dec 2026 (BAGS: reports are text and fault picks only), so the only
 * job left is deleting files already stored (photos attached to older reports) from the database and the disk.
 */
@Service
public class FileService {

    private final StoredFileRepository repo;
    private final StorageService storage;
    private final AuditService audit;

    public FileService(StoredFileRepository repo, StorageService storage, AuditService audit) {
        this.repo = repo;
        this.storage = storage;
        this.audit = audit;
    }

    /** Delete without a signed-in user (clean-up jobs). */
    @Transactional
    public void deleteAsSystem(UUID id, String reason) {
        repo.findById(id).ifPresent(f -> {
            repo.delete(f);
            storage.delete(f.getStorageKey());
            audit.recordAs(null, null, "FILE_DELETED", "file", id.toString(), reason);
        });
    }
}
