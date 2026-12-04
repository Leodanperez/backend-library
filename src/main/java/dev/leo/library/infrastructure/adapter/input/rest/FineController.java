package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.request.FinePayRequest;
import dev.leo.library.application.dto.request.FineRequest;
import dev.leo.library.application.dto.request.FineWaiveRequest;
import dev.leo.library.application.dto.response.FineResponse;
import dev.leo.library.domain.model.FineStatus;
import dev.leo.library.domain.model.FineType;
import dev.leo.library.domain.port.input.FineUseCase;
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

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/fines")
@RequiredArgsConstructor
@Tag(name = "Fines", description = "Multas por atraso, pérdida o daño")
public class FineController {

    private final FineUseCase useCase;

    @Operation(summary = "Listar multas con filtros (personal de biblioteca)")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public PaginatedResponse<FineResponse> findAll(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) FineStatus status,
            @RequestParam(required = false) FineType type,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int perPage) {
        return useCase.findAll(userId, status, type, page, perPage);
    }

    @Operation(summary = "Listar mis multas")
    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'STAFF')")
    public PaginatedResponse<FineResponse> findMine(
            @RequestParam(required = false) FineStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int perPage,
            @AuthenticationPrincipal UserPrincipal principal) {
        return useCase.findMine(principal.user().getId(), status, page, perPage);
    }

    @Operation(summary = "Consultar mi deuda pendiente")
    @GetMapping("/my/debt")
    @PreAuthorize("hasAnyRole('STUDENT', 'TEACHER', 'STAFF')")
    public Map<String, BigDecimal> myDebt(@AuthenticationPrincipal UserPrincipal principal) {
        return Map.of("pendingDebt", useCase.pendingDebt(principal.user().getId()));
    }

    @Operation(summary = "Obtener multa por ID")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public FineResponse findById(@PathVariable Long id) {
        return useCase.findById(id);
    }

    @Operation(summary = "Registrar una multa manual")
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<SuccessResponse> create(@Valid @RequestBody FineRequest dto,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        useCase.create(dto, principal.user().getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SuccessResponse.of(HttpStatus.CREATED.value(), "Multa registrada correctamente"));
    }

    @Operation(summary = "Registrar el pago de una multa")
    @PatchMapping("/{id}/pay")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<SuccessResponse> pay(@PathVariable Long id, @Valid @RequestBody FinePayRequest dto,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        useCase.pay(id, dto, principal.user().getId());
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Pago registrado correctamente"));
    }

    @Operation(summary = "Condonar una multa (solo ADMIN)")
    @PatchMapping("/{id}/waive")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> waive(@PathVariable Long id, @Valid @RequestBody FineWaiveRequest dto,
                                                 @AuthenticationPrincipal UserPrincipal principal) {
        useCase.waive(id, dto, principal.user().getId());
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Multa condonada correctamente"));
    }
}