package dev.leo.library.application.dto.response;

import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.ReservationEntity;

import java.time.Instant;

public record ReservationResponse(
        Long id,
        Long bookId,
        String bookTitle,
        Long userId,
        String userName,
        ReservationStatus status,
        Long queuePosition,
        Long bookCopyId,
        String copyCode,
        Instant readyAt,
        Instant expiresAt,
        Instant createdAt
) {
    public static ReservationResponse from(ReservationEntity r, Long queuePosition) {
        return new ReservationResponse(
                r.getId(), r.getBook().getId(), r.getBook().getTitle(),
                r.getUser().getId(), r.getUser().getFirstName() + " " + r.getUser().getLastName(),
                r.getStatus(), queuePosition,
                r.getBookCopy() != null ? r.getBookCopy().getId() : null,
                r.getBookCopy() != null ? r.getBookCopy().getCode() : null,
                r.getReadyAt(), r.getExpiresAt(), r.getCreatedAt());
    }
}