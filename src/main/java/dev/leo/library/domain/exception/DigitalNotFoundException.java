package dev.leo.library.domain.exception;

public class DigitalNotFoundException extends RuntimeException {
    public DigitalNotFoundException(Long bookId) {
        super("El libro " + bookId + " no tiene una versión digital disponible");
    }
}
