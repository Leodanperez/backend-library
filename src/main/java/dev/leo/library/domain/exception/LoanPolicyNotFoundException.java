package dev.leo.library.domain.exception;

public class LoanPolicyNotFoundException extends RuntimeException {
    public LoanPolicyNotFoundException(Long id) {
        super("Política de préstamo no encontrada con id: " + id);
    }
}