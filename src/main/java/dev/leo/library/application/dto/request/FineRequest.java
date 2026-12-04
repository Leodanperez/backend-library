package dev.leo.library.application.dto.request;

import dev.leo.library.domain.model.FineType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record FineRequest(
        @NotNull(message = "El usuario es obligatorio")
        Long userId,

        @NotNull(message = "El préstamo es obligatorio: solo se puede multar a un usuario por un préstamo suyo")
        Long loanId,

        @NotNull(message = "El tipo de multa es obligatorio")
        FineType type,

        @NotNull(message = "El monto es obligatorio")
        @DecimalMin(value = "0.01", message = "El monto debe ser mayor a 0")
        BigDecimal amount,

        @Size(max = 500, message = "El motivo no puede superar los 500 caracteres")
        String reason
) {}