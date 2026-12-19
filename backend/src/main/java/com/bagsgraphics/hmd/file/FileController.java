package com.bagsgraphics.hmd.file;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.file.FileService.FileContent;
import com.bagsgraphics.hmd.file.FileService.FileResponse;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileService files;

    public FileController(FileService files) {
        this.files = files;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('tickets:report')") // only fault photos are uploaded here
    public FileResponse upload(@RequestParam("file") MultipartFile file) {
        return files.upload(CurrentUser.requireId(), file);
    }

    @GetMapping("/{id}")
    public FileResponse meta(@PathVariable UUID id) {
        return files.meta(id);
    }

    /** Always served as an attachment with the detected type, so uploaded files never run in the page. */
    @GetMapping("/{id}/content")
    public ResponseEntity<InputStreamResource> content(@PathVariable UUID id) {
        FileContent fc = files.open(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(fc.meta().getContentType()))
                .contentLength(fc.meta().getSizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fc.meta().getOriginalName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(new InputStreamResource(fc.stream()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        files.delete(id);
    }
}
