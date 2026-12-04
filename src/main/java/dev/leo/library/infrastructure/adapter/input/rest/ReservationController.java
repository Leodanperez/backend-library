package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.request.ReservationRequest;
import dev.leo.library.application.dto.response.ReservationResponse;
import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.domain.port.input.ReservationUseCase;
import dev.leo.library.infrastructure.security.UserPrincipal;
import dev.leo.library.shared.dto.PaginatedResponse;
import dev.leo.library.shared.dto.SuccessResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reservations")
@RequiredArgsConstructor
@Tag(name = "Reservations", description = "Cola de espera para libros sin ejemplares disponibles")
public class ReservationController {

    private final ReservationUseCase useCase;

    @Operation(summary = "Listar reservas (personal de biblioteca)")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public PaginatedResponse<ReservationResponse> findAll(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long bookId,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int perPage) {
        return useCase.findAll(userId, bookId, status, page, perPage);
    }

    @Operation(summary = "Listar mis reservas")
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'STAFF')")
    public PaginatedResponse<ReservationResponse> findMine(
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int perPage,
            @AuthenticationPrincipal UserPrincipal principal) {
        return useCase.findAll(principal.user().getId(), null, status, page, perPage);
    }

    @Operation(summary = "Reservar un libro sin ejemplares disponibles")
    @PostMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'STAFF')")
    public ResponseEntity<SuccessResponse> create(@Valid @RequestBody ReservationRequest dto,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        useCase.create(dto.bookId(), principal.user().getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.of(HttpStatus.CREATED.value(), "Reserva registrada correctamente"));
    }

    @Operation(summary = "Cancelar mi reserva")
    @PatchMapping("/{id}/cancel/my")
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'STAFF')")
    public ResponseEntity<SuccessResponse> cancelMine(@PathVariable Long id,
                                                      @AuthenticationPrincipal UserPrincipal principal) {
        useCase.cancelByUser(id, principal.user().getId());
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Reserva cancelada correctamente"));
    }

    @Operation(summary = "Cancelar una reserva (personal de biblioteca)")
    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<SuccessResponse> cancel(@PathVariable Long id) {
        useCase.cancel(id);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Reserva cancelada correctamente"));
    }
}