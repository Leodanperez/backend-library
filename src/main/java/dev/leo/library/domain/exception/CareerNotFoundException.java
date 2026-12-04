package dev.leo.library.domain.exception;

public class CareerNotFoundException extends RuntimeException {
    public CareerNotFoundException(Long id) {
        super("Carrera no encontrada con id: " + id);
    }
}