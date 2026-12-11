package dev.leo.library.shared.exception;

import dev.leo.library.domain.exception.*;
import dev.leo.library.domain.exception.ExamNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({
        AuthorNotFoundException.class,
        BookNotFoundException.class,
        BookCopyNotFoundException.class,
        CategoryNotFoundException.class,
        LoanNotFoundException.class,
        UserNotFoundException.class,
        LoanStatusNotFoundException.class,
        PublisherNotFoundException.class,
        LocationNotFoundException.class,
        ExamNotFoundException.class,
        FineNotFoundException.class,
        LoanPolicyNotFoundException.class,
        ReservationNotFoundException.class,
        DigitalNotFoundException.class,
        FacultyNotFoundException.class,
        CareerNotFoundException.class
    })
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleNotFound(RuntimeException ex) {
        return Map.of("error", ex.getMessage());
    }

    @ExceptionHandler(DownloadNotAllowedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Map<String, String> handleDownloadNotAllowed(DownloadNotAllowedException ex) {
        return Map.of("error", ex.getMessage());
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.CONTENT_TOO_LARGE)
    public Map<String, String> handleUploadTooLarge(org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
        return Map.of("error", "El archivo supera el tamaño máximo permitido para subir");
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> handleConflict(IllegalStateException ex) {
        return Map.of("error", ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleBadRequest(IllegalArgumentException ex) {
        return Map.of("error", ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleValidation(MethodArgumentNotValidException ex) {
        return ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        f -> f.getField(),
                        f -> f.getDefaultMessage(),
                        (a, b) -> a
                ));
    }
}
