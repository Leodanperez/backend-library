package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.request.CareerRequest;
import dev.leo.library.application.dto.response.CareerResponse;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.domain.port.input.CareerUseCase;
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
@RequestMapping("/api/v1/careers")
@RequiredArgsConstructor
@Tag(name = "Carreras", description = "Gestión de carreras")
public class CareerController {

    private final CareerUseCase useCase;

    @Operation(summary = "Listar carreras con filtros y paginación")
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public PaginatedResponse<CareerResponse> findAll(
            @RequestParam(required = false) String q, @RequestParam(required = false) Long facultyId, @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int perPage) {
        return useCase.findAll(q, facultyId, active, page, perPage);
    }

    @Operation(summary = "Listar carreras activas para selects")
    @GetMapping("/select")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public List<SelectItem> select(@RequestParam(required = false) Long facultyId) {
        return useCase.findAllForSelect(facultyId);
    }

    @Operation(summary = "Obtener carrera por ID")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public CareerResponse findById(@PathVariable Long id) {
        return useCase.findById(id);
    }

    @Operation(summary = "Crear carrera")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> save(@Valid @RequestBody CareerRequest dto) {
        CareerResponse saved = useCase.save(dto);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(saved.id()).toUri();
        return ResponseEntity.created(location)
                .body(SuccessResponse.of(HttpStatus.CREATED.value(), "Carrera creada correctamente"));
    }

    @Operation(summary = "Actualizar carrera")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> update(@PathVariable Long id, @Valid @RequestBody CareerRequest dto) {
        useCase.update(id, dto);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Carrera actualizada correctamente"));
    }

    @Operation(summary = "Activar carrera")
    @PatchMapping("/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> activate(@PathVariable Long id) {
        useCase.activate(id);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Carrera activada correctamente"));
    }

    @Operation(summary = "Desactivar carrera")
    @PatchMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> deactivate(@PathVariable Long id) {
        useCase.deactivate(id);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Carrera desactivada correctamente"));
    }

    @Operation(summary = "Eliminar carrera")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SuccessResponse> delete(@PathVariable Long id) {
        useCase.delete(id);
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Carrera eliminada correctamente"));
    }
}