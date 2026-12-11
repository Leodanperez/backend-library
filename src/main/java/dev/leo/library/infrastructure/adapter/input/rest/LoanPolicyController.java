package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.request.LoanPolicyRequest;
import dev.leo.library.application.dto.response.LoanPolicyResponse;
import dev.leo.library.domain.port.input.LoanPolicyUseCase;
import dev.leo.library.infrastructure.security.UserPrincipal;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/loan-policies")
@RequiredArgsConstructor
@Tag(name = "Loan Policies", description = "Política de préstamo por tipo de usuario")
public class LoanPolicyController {

    private final LoanPolicyUseCase useCase;

    @Operation(summary = "Listar políticas de préstamo por tipo de usuario")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public List<LoanPolicyResponse> findAll() {
        return useCase.findAll();
    }

    @GetMapping("/my")
    @Operation(summary = "Obtener la política de préstamo que aplica a mi rol")
    public LoanPolicyResponse mine(@AuthenticationPrincipal UserPrincipal principal) {
        return useCase.findForRole(principal.user().getRole());
    }

    @Operation(summary = "Obtener política de préstamo por ID")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public LoanPolicyResponse findById(@PathVariable Long id) {
        return useCase.findById(id);
    }

    @Operation(summary = "Actualizar política de préstamo (ADMIN y LIBRARIAN)")
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<SuccessResponse> update(@PathVariable Long id, @Valid @RequestBody LoanPolicyRequest dto) {
        useCase.update(id, dto);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Política actualizada correctamente"));
    }
}