package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.response.ReportResponse;
import dev.leo.library.application.service.ReportService;
import dev.leo.library.shared.dto.PaginatedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
@Tag(name = "Reports", description = "Reportes administrativos y exportación CSV")
public class ReportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final ReportService service;

    @Operation(summary = "Resumen general para el panel de administración")
    @GetMapping("/dashboard")
    public ReportResponse.Dashboard dashboard() {
        return service.dashboard();
    }

    @Operation(summary = "Préstamos agrupados por día, semana o mes")
    @GetMapping("/loans-by-period")
    public List<ReportResponse.PeriodCount> loansByPeriod(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "day") String unit) {
        LocalDate end = to != null ? to : LocalDate.now();
        return service.loansByPeriod(from != null ? from : end.minusDays(30), end, unit);
    }

    @Operation(summary = "Libros más prestados en un rango de fechas")
    @GetMapping("/top-books")
    public List<ReportResponse.TopBook> topBooks(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "10") int limit) {
        LocalDate end = to != null ? to : LocalDate.now();
        return service.topBooks(from != null ? from : end.minusDays(30), end, limit);
    }

    @Operation(summary = "Préstamos vencidos (morosos)")
    @GetMapping("/top-digital")
    public List<ReportResponse.TopDigital> topDigital(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "10") int limit) {
        LocalDate end = to != null ? to : LocalDate.now();
        return service.topDigital(from != null ? from : end.minusDays(30), end, limit);
    }

    @GetMapping("/overdue")
    public PaginatedResponse<ReportResponse.OverdueLoan> overdue(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int perPage) {
        return service.overdueLoans(page, perPage);
    }

    @Operation(summary = "Inventario de ejemplares por estado y ubicación")
    @GetMapping("/inventory")
    public ReportResponse.Inventory inventory() {
        return service.inventory();
    }

    @Operation(summary = "Totales de multas por estado")
    @GetMapping("/fines")
    public List<ReportResponse.FineTotals> fines(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        return service.fineTotals(from != null ? from : end.minusDays(30), end);
    }

    @Operation(summary = "Multas por tipo y estado: deuda vigente, recaudado y condonado en el rango")
    @GetMapping("/fines-breakdown")
    public List<ReportResponse.FineBreakdown> finesBreakdown(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        return service.fineBreakdown(from != null ? from : end.minusDays(30), end);
    }

    @Operation(summary = "Exportar préstamos a CSV")
    @GetMapping("/export/loans.csv")
    public ResponseEntity<byte[]> exportLoans(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        return csv("prestamos.csv", service.loansCsv(from != null ? from : end.minusDays(30), end));
    }

    @Operation(summary = "Exportar morosos a CSV")
    @GetMapping("/export/overdue.csv")
    public ResponseEntity<byte[]> exportOverdue() {
        return csv("morosos.csv", service.overdueCsv());
    }

    @Operation(summary = "Exportar multas a CSV")
    @GetMapping("/export/fines.csv")
    public ResponseEntity<byte[]> exportFines(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now();
        return csv("multas.csv", service.finesCsv(from != null ? from : end.minusDays(30), end));
    }

    @Operation(summary = "Exportar inventario a CSV")
    @GetMapping("/export/inventory.csv")
    public ResponseEntity<byte[]> exportInventory() {
        return csv("inventario.csv", service.inventoryCsv());
    }

    private static ResponseEntity<byte[]> csv(String filename, byte[] body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .contentType(CSV)
                .body(body);
    }
}