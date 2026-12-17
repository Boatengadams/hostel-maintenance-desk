package com.bagsgraphics.hmd.audit;

import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.audit.AuditService.AuditResponse;
import com.bagsgraphics.hmd.common.PageResponse;

@RestController
@RequestMapping("/api/admin/audit")
public class AuditController {

    private final AuditService audit;

    public AuditController(AuditService audit) {
        this.audit = audit;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('audit:read')")
    public PageResponse<AuditResponse> search(@RequestParam(required = false) String action,
                                              @RequestParam(required = false) String actor,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "50") int size) {
        return audit.search(action, actor, PageResponse.pageable(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }
}
