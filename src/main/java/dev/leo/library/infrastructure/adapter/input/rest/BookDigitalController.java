package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.request.DigitalSettingsRequest;
import dev.leo.library.application.dto.response.DigitalFile;
import dev.leo.library.application.dto.response.DigitalInfoResponse;
import dev.leo.library.application.service.BookDigitalService;
import dev.leo.library.domain.model.UserRole;
import dev.leo.library.infrastructure.security.UserPrincipal;
import dev.leo.library.shared.dto.SuccessResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Edición digital (PDF) de los libros. Todo requiere sesión; no hay enlaces públicos. */
@RestController
@RequestMapping("/api/v1/books/{bookId}/digital")
@RequiredArgsConstructor
@Tag(name = "Digital books", description = "Libros en PDF para lectura en línea")
public class BookDigitalController {

    private final BookDigitalService service;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @Operation(summary = "Estado de la edición digital del libro y sus estadísticas de uso")
    public DigitalInfoResponse info(@PathVariable Long bookId) {
        return service.info(bookId);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @Operation(summary = "Subir o reemplazar el PDF del libro",
            description = "Multipart con el campo `file` (PDF) y `allowDownload` (por defecto false: solo lectura en línea).")
    public ResponseEntity<DigitalInfoResponse> upload(@PathVariable Long bookId,
                                                      @RequestPart("file") MultipartFile file,
                                                      @RequestParam(defaultValue = "false") boolean allowDownload) {
        if (file.isEmpty()) throw new IllegalArgumentException("El archivo está vacío");
        try {
            DigitalInfoResponse info = service.upload(bookId, file.getOriginalFilename(), file.getInputStream(), allowDownload);
            return ResponseEntity.status(HttpStatus.CREATED).body(info);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo enviado", e);
        }
    }

    @PatchMapping("/settings")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @Operation(summary = "Permitir o no la descarga del PDF")
    public DigitalInfoResponse settings(@PathVariable Long bookId, @RequestBody DigitalSettingsRequest request) {
        return service.updateSettings(bookId, request.allowDownload());
    }

    @DeleteMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    @Operation(summary = "Quitar la edición digital del libro")
    public ResponseEntity<SuccessResponse> remove(@PathVariable Long bookId) {
        service.remove(bookId);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Edición digital eliminada correctamente"));
    }

    @GetMapping("/file")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Leer el PDF en línea", description = "Se sirve para mostrarse en el navegador (inline) y queda registrada la lectura.")
    public ResponseEntity<Resource> read(@PathVariable Long bookId, @AuthenticationPrincipal UserPrincipal principal) {
        return respond(service.open(bookId, principal.user().getId(), false, isStaff(principal)), false);
    }

    @GetMapping("/download")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Descargar el PDF", description = "Solo si el libro lo permite (el personal de biblioteca siempre puede).")
    public ResponseEntity<Resource> download(@PathVariable Long bookId, @AuthenticationPrincipal UserPrincipal principal) {
        return respond(service.open(bookId, principal.user().getId(), true, isStaff(principal)), true);
    }

    private static boolean isStaff(UserPrincipal principal) {
        UserRole role = principal.user().getRole();
        return role == UserRole.ADMIN || role == UserRole.LIBRARIAN;
    }

    private static ResponseEntity<Resource> respond(DigitalFile file, boolean attachment) {
        ContentDisposition disposition = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .contentLength(file.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(file.resource());
    }
}
