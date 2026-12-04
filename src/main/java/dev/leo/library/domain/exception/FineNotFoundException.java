package dev.leo.library.domain.exception;

public class FineNotFoundException extends RuntimeException {
    public FineNotFoundException(Long id) {
        super("Multa no encontrada con id: " + id);
    }
}