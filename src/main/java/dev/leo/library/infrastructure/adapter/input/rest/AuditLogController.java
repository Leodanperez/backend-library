package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.response.AuditLogResponse;
import dev.leo.library.application.service.AuditLogService;
import dev.leo.library.shared.dto.PaginatedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/audit-logs")
@RequiredArgsConstructor
@Tag(name = "Audit", description = "Bitácora de operaciones")
public class AuditLogController {

    private final AuditLogService service;

    @Operation(summary = "Consultar la bitácora de auditoría (solo ADMIN)")
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PaginatedResponse<AuditLogResponse> findAll(
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(required = false) String method,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int perPage) {
        return service.findAll(actorId, entityType, entityId, method, from, to, page, perPage);
    }
}