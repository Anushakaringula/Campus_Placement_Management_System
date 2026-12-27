package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.AuditLogQuery;
import com.iiitbasar.placement.dto.AuditLogResponse;
import com.iiitbasar.placement.dto.AuditLogSummary;
import com.iiitbasar.placement.dto.PageResponse;
import com.iiitbasar.placement.service.AuditService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** The TPO reads the audit log. There is no endpoint that adds, changes or deletes a record. */
@RestController
@RequestMapping("/api/tpo/audit-logs")
public class TpoAuditLogController {

    private final AuditService auditService;

    public TpoAuditLogController(AuditService auditService) {
        this.auditService = auditService;
    }

    /** The parameters are read from the query string, such as ?role=TPO&sort=OLDEST. */
    @GetMapping
    public PageResponse<AuditLogSummary> search(@Valid AuditLogQuery query) {
        return auditService.search(query);
    }

    @GetMapping("/{id}")
    public AuditLogResponse get(@PathVariable Long id) {
        return auditService.get(id);
    }
}
