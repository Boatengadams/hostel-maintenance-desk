package com.bagsgraphics.hmd.file;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import org.apache.tika.Tika;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.auth.Tokens;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.AppProperties;
import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.user.Permissions;

/**
 * Upload checks: size limit, type detected from the file's bytes (not its name or the browser's claim),
 * an allow-list of types, a cleaned file name, and server-generated storage keys.
 */
@Service
public class FileService {

    private final StoredFileRepository repo;
    private final StorageService storage;
    private final AuditService audit;
    private final AppProperties.Storage cfg;
    private final Tika tika = new Tika();
    static final int MAX_UPLOADS_PER_DAY = 30;

    private final java.util.List<FileInUseCheck> inUseChecks;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public FileService(StoredFileRepository repo, StorageService storage, AuditService audit, AppProperties props,
                       java.util.List<FileInUseCheck> inUseChecks, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.inUseChecks = inUseChecks;
        this.jdbc = jdbc;
        this.repo = repo;
        this.storage = storage;
        this.audit = audit;
        this.cfg = props.storage();
    }

    public record FileResponse(UUID id, String name, String contentType, long size, Instant createdAt) {
        static FileResponse from(StoredFile f) {
            return new FileResponse(f.getId(), f.getOriginalName(), f.getContentType(), f.getSizeBytes(), f.getCreatedAt());
        }
    }

    public record FileContent(StoredFile meta, InputStream stream) {}

    @Transactional
    public FileResponse upload(UUID ownerId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("empty_file", "Choose a file to upload.");
        }
        // Daily cap counts UPLOADS (audit log), not files kept: deleting a loose upload doesn't give the slot back.
        // A per-owner lock (held to the end of this transaction) makes parallel uploads count one after another.
        jdbc.queryForObject("select pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, "upload:" + ownerId);
        Integer uploadsToday = jdbc.queryForObject("""
                select count(*) from audit_events where action = 'FILE_UPLOADED' and actor_id = ? and created_at > ?
                """, Integer.class, ownerId, java.sql.Timestamp.from(Instant.now().minus(java.time.Duration.ofDays(1))));
        if (uploadsToday != null && uploadsToday >= MAX_UPLOADS_PER_DAY) {
            throw ApiException.conflict("too_many_uploads", "You have uploaded too many files today. Try again tomorrow.");
        }
        if (file.getSize() > cfg.maxBytes()) {
            throw ApiException.badRequest("file_too_large", "The file is larger than " + (cfg.maxBytes() / 1_048_576) + " MB.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String detected = tika.detect(bytes);
        if (!cfg.allowedTypes().contains(detected)) {
            throw ApiException.badRequest("file_type_not_allowed", "This type of file is not allowed.");
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String key = "%d/%02d/%s".formatted(today.getYear(), today.getMonthValue(), UUID.randomUUID());
        storage.put(key, bytes);
        StoredFile saved = repo.save(new StoredFile(ownerId, cleanName(file.getOriginalFilename()), detected,
                bytes.length, Tokens.sha256(bytes), key));
        // Committed at once (own transaction), so the next upload in line already counts it.
        audit.recordAs(ownerId, null, "FILE_UPLOADED", "file", saved.getId().toString(), detected + ", " + bytes.length + " bytes");
        return FileResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public FileResponse meta(UUID id) {
        return FileResponse.from(findAllowed(id));
    }

    @Transactional(readOnly = true)
    public FileContent open(UUID id) {
        StoredFile f = findAllowed(id);
        return new FileContent(f, storage.get(f.getStorageKey()));
    }

    @Transactional
    public void delete(UUID id) {
        StoredFile f = findAllowed(id);
        for (FileInUseCheck c : inUseChecks) {
            c.inUse(id).ifPresent(reason -> {
                throw ApiException.conflict("file_in_use", reason);
            });
        }
        repo.delete(f);
        storage.delete(f.getStorageKey());
        audit.record("FILE_DELETED", "file", id.toString(), f.getOriginalName());
    }

    /** For modules that attach uploads to their records: the file must exist, belong to the owner and be an image. */
    @Transactional(readOnly = true)
    public StoredFile requireOwnedImage(UUID fileId, UUID ownerId) {
        StoredFile f = repo.findById(fileId).filter(x -> x.getOwnerId().equals(ownerId))
                .orElseThrow(() -> ApiException.badRequest("bad_photo", "One of the photos was not found. Upload it again."));
        if (!f.getContentType().startsWith("image/")) {
            throw ApiException.badRequest("bad_photo", "Only photos (JPEG, PNG or WebP) can be attached.");
        }
        return f;
    }

    /** Read a file after the CALLER has checked access through its own rules (e.g. ticket viewers). */
    @Transactional(readOnly = true)
    public FileContent openAsSystem(UUID id) {
        StoredFile f = repo.findById(id).orElseThrow(() -> ApiException.notFound("File"));
        return new FileContent(f, storage.get(f.getStorageKey()));
    }

    /** Delete without a signed-in user (retention jobs). */
    @Transactional
    public void deleteAsSystem(UUID id, String reason) {
        repo.findById(id).ifPresent(f -> {
            repo.delete(f);
            storage.delete(f.getStorageKey());
            audit.recordAs(null, null, "FILE_DELETED", "file", id.toString(), reason);
        });
    }

    /** Owners see their own files; files:manage-all sees everything. Others get 404, not 403, to hide existence. */
    private StoredFile findAllowed(UUID id) {
        StoredFile f = repo.findById(id).orElseThrow(() -> ApiException.notFound("File"));
        boolean owner = CurrentUser.id().map(f.getOwnerId()::equals).orElse(false);
        if (!owner && !CurrentUser.hasAuthority(Permissions.FILES_MANAGE_ALL)) {
            throw ApiException.notFound("File");
        }
        return f;
    }

    static String cleanName(String original) {
        if (original == null || original.isBlank()) {
            return "file";
        }
        String base = original.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^A-Za-z0-9._ -]", "_").strip();
        if (base.isEmpty() || base.chars().allMatch(c -> c == '.')) {
            return "file";
        }
        return base.length() > 150 ? base.substring(base.length() - 150) : base;
    }
}
