package dev.leo.library.application.dto.request;

import jakarta.validation.constraints.NotNull;

public record ReservationRequest(
        @NotNull(message = "El libro es obligatorio")
        Long bookId
) {}