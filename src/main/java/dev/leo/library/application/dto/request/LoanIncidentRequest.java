package dev.leo.library.application.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Pérdida o daño de un ejemplar. Si no se envía monto se usa el precio del ejemplar (solo en pérdida). */
public record LoanIncidentRequest(
        @DecimalMin(value = "0.00", message = "El monto no puede ser negativo")
        BigDecimal amount,

        @Size(max = 500, message = "Las observaciones no pueden superar los 500 caracteres")
        String observations
) {}