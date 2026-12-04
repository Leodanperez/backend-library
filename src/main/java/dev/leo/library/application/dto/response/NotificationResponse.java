package dev.leo.library.application.dto.response;

import dev.leo.library.domain.model.NotificationType;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.NotificationEntity;

import java.time.Instant;

public record NotificationResponse(Long id, NotificationType type, String title, String message,
                                   boolean read, Instant createdAt) {
    public static NotificationResponse from(NotificationEntity n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getReadAt() != null, n.getCreatedAt());
    }
}