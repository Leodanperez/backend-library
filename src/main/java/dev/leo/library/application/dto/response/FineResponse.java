package dev.leo.library.application.dto.response;

import dev.leo.library.domain.model.FineStatus;
import dev.leo.library.domain.model.FineType;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.FineEntity;

import java.math.BigDecimal;
import java.time.Instant;

public record FineResponse(
        Long id,
        Long userId,
        String userName,
        String userEmail,
        Long loanId,
        String bookTitle,
        FineType type,
        BigDecimal amount,
        FineStatus status,
        String reason,
        Instant issuedAt,
        Instant paidAt,
        String paymentMethod,
        String paymentReference
) {
    public static FineResponse from(FineEntity f) {
        return new FineResponse(
                f.getId(),
                f.getUser().getId(),
                f.getUser().getFirstName() + " " + f.getUser().getLastName(),
                f.getUser().getEmail(),
                f.getLoan() != null ? f.getLoan().getId() : null,
                f.getLoan() != null ? f.getLoan().getBookCopy().getBook().getTitle() : null,
                f.getType(), f.getAmount(), f.getStatus(), f.getReason(),
                f.getCreatedAt(), f.getPaidAt(), f.getPaymentMethod(), f.getPaymentReference()
        );
    }
}