package dev.leo.library.domain.exception;

public class FacultyNotFoundException extends RuntimeException {
    public FacultyNotFoundException(Long id) {
        super("Facultad no encontrada con id: " + id);
    }
}