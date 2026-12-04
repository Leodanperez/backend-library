package dev.leo.library.application.dto.response;

import dev.leo.library.infrastructure.adapter.output.persistence.entity.AuditLogEntity;

import java.time.Instant;

public record AuditLogResponse(Long id, Long actorId, String actorEmail, String actorRole, String httpMethod,
                               String path, String entityType, Long entityId, String action, int status,
                               String ipAddress, Instant createdAt) {
    public static AuditLogResponse from(AuditLogEntity a) {
        return new AuditLogResponse(a.getId(), a.getActorId(), a.getActorEmail(), a.getActorRole(), a.getHttpMethod(),
                a.getPath(), a.getEntityType(), a.getEntityId(), a.getAction(), a.getStatus(),
                a.getIpAddress(), a.getCreatedAt());
    }
}