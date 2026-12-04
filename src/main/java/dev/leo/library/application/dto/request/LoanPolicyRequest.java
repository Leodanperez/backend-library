package dev.leo.library.application.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record LoanPolicyRequest(
        @NotNull(message = "Los días de préstamo son obligatorios")
        @Min(value = 1, message = "Los días de préstamo deben ser al menos 1")
        Integer loanDays,

        @NotNull(message = "El máximo de préstamos activos es obligatorio")
        @Min(value = 1, message = "El máximo de préstamos activos debe ser al menos 1")
        Integer maxActiveLoans,

        @NotNull(message = "El máximo de renovaciones es obligatorio")
        @Min(value = 0, message = "El máximo de renovaciones no puede ser negativo")
        Integer maxRenewals,

        @NotNull(message = "Los días por renovación son obligatorios")
        @Min(value = 1, message = "Los días por renovación deben ser al menos 1")
        Integer renewalDays,

        @NotNull(message = "El monto de multa por día es obligatorio")
        @DecimalMin(value = "0.00", message = "La multa por día no puede ser negativa")
        BigDecimal finePerDay,

        @NotNull(message = "La deuda máxima permitida es obligatoria")
        @DecimalMin(value = "0.00", message = "La deuda máxima no puede ser negativa")
        BigDecimal maxPendingFine
) {}