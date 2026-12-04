package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.request.FacultyRequest;
import dev.leo.library.application.dto.response.FacultyResponse;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.domain.port.input.FacultyUseCase;
import dev.leo.library.shared.dto.PaginatedResponse;
import dev.leo.library.shared.dto.SuccessResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/v1/faculties")
@RequiredArgsConstructor
@Tag(name = "Facultades", description = "Gestión de facultades")
public class FacultyController {

    private final FacultyUseCase useCase;

    @Operation(summary = "Listar facultades con filtros y paginación")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public PaginatedResponse<FacultyResponse> findAll(
            @RequestParam(required = false) String q, @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int perPage) {
        return useCase.findAll(q, active, page, perPage);
    }

    @Operation(summary = "Listar facultades activas para selects")
    @GetMapping("/select")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public List<SelectItem> select() {
        return useCase.findAllForSelect();
    }

    @Operation(summary = "Obtener facultad por ID")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public FacultyResponse findById(@PathVariable Long id) {
        return useCase.findById(id);
    }

    @Operation(summary = "Crear facultad")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> save(@Valid @RequestBody FacultyRequest dto) {
        FacultyResponse saved = useCase.save(dto);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(saved.id()).toUri();
        return ResponseEntity.created(location)
                .body(SuccessResponse.of(HttpStatus.CREATED.value(), "Facultad creada correctamente"));
    }

    @Operation(summary = "Actualizar facultad")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> update(@PathVariable Long id, @Valid @RequestBody FacultyRequest dto) {
        useCase.update(id, dto);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Facultad actualizada correctamente"));
    }

    @Operation(summary = "Activar facultad")
    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> activate(@PathVariable Long id) {
        useCase.activate(id);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Facultad activada correctamente"));
    }

    @Operation(summary = "Desactivar facultad")
    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> deactivate(@PathVariable Long id) {
        useCase.deactivate(id);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Facultad desactivada correctamente"));
    }

    @Operation(summary = "Eliminar facultad")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> delete(@PathVariable Long id) {
        useCase.delete(id);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Facultad eliminada correctamente"));
    }
}