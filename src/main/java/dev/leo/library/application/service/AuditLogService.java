package dev.leo.library.application.service;

import dev.leo.library.application.dto.response.AuditLogResponse;
import dev.leo.library.infrastructure.adapter.output.persistence.adapter.AuditLogSpec;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.AuditLogEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.AuditLogJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogJpaRepository repository;

    public PaginatedResponse<AuditLogResponse> findAll(Long actorId, String entityType, Long entityId, String method,
                                                       Instant from, Instant to, int page, int perPage) {
        Page<AuditLogEntity> result = repository.findAll(
                AuditLogSpec.filter(actorId, entityType, entityId, method, from, to),
                PageRequest.of(page - 1, perPage, Sort.by("createdAt").descending()));
        return PaginatedResponse.of(result.getContent().stream().map(AuditLogResponse::from).toList(),
                page, perPage, result.getTotalElements());
    }

    public void record(AuditLogEntity entry) {
        repository.save(entry);
    }
}