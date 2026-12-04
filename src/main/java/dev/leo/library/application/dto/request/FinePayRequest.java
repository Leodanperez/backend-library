package dev.leo.library.application.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FinePayRequest(
        @NotBlank(message = "El método de pago es obligatorio")
        @Size(max = 50, message = "El método de pago no puede superar los 50 caracteres")
        String paymentMethod,

        @Size(max = 100, message = "La referencia no puede superar los 100 caracteres")
        String paymentReference
) {}