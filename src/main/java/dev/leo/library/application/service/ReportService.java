package dev.leo.library.application.service;

import dev.leo.library.application.dto.response.ReportResponse;
import dev.leo.library.domain.model.CopyStatus;
import dev.leo.library.domain.model.DigitalAccessType;
import dev.leo.library.domain.model.FineStatus;
import dev.leo.library.domain.model.FineType;
import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookCopyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.FineEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanEntity;
import dev.leo.library.shared.dto.PaginatedResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class ReportService {

    private static final int MAX_RANGE_DAYS = 366;
    private static final int MAX_EXPORT_ROWS = 50_000;
    private static final Set<String> UNITS = Set.of("day", "week", "month");

    @PersistenceContext
    private EntityManager em;

    public ReportResponse.Dashboard dashboard() {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        Arrays.stream(CopyStatus.values()).forEach(s -> byStatus.put(s.name(), 0L));
        em.createQuery("SELECT c.status, COUNT(c) FROM BookCopyEntity c GROUP BY c.status", Object[].class)
                .getResultList().forEach(r -> byStatus.put(((CopyStatus) r[0]).name(), (Long) r[1]));

        Object[] fines = em.createQuery("SELECT COUNT(f), COALESCE(SUM(f.amount), 0) FROM FineEntity f WHERE f.status = :s", Object[].class)
                .setParameter("s", FineStatus.PENDING).getSingleResult();

        return new ReportResponse.Dashboard(
                count("SELECT COUNT(u) FROM UserEntity u WHERE u.active = true"),
                count("SELECT COUNT(b) FROM BookEntity b WHERE b.active = true"),
                byStatus.values().stream().mapToLong(Long::longValue).sum(),
                byStatus,
                count("SELECT COUNT(l) FROM LoanEntity l WHERE l.loanStatus.name IN ('PENDING', 'OVERDUE')"),
                count("SELECT COUNT(l) FROM LoanEntity l WHERE l.loanStatus.name = 'OVERDUE' "
                        + "OR (l.loanStatus.name = 'PENDING' AND l.dueDate < :now)", "now", now),
                count("SELECT COUNT(l) FROM LoanEntity l WHERE l.loanStatus.name = 'REQUESTED'"),
                count("SELECT COUNT(l) FROM LoanEntity l WHERE l.loanStatus.name NOT IN ('REQUESTED', 'CANCELLED') AND l.loanDate >= :d",
                        "d", now.minusDays(30)),
                em.createQuery("SELECT COUNT(r) FROM ReservationEntity r WHERE r.status = :s", Long.class)
                        .setParameter("s", ReservationStatus.WAITING).getSingleResult(),
                em.createQuery("SELECT COUNT(r) FROM ReservationEntity r WHERE r.status = :s", Long.class)
                        .setParameter("s", ReservationStatus.READY).getSingleResult(),
                (Long) fines[0],
                (BigDecimal) fines[1],
                count("SELECT COUNT(b) FROM BookEntity b WHERE b.active = true AND b.digitalFileKey IS NOT NULL"),
                em.createQuery("SELECT COUNT(a) FROM DigitalAccessEntity a WHERE a.type = :t AND a.createdAt >= :d", Long.class)
                        .setParameter("t", DigitalAccessType.READ)
                        .setParameter("d", Instant.now().minus(30, ChronoUnit.DAYS)).getSingleResult()
        );
    }

    public List<ReportResponse.PeriodCount> loansByPeriod(LocalDate from, LocalDate to, String unit) {
        validateRange(from, to);
        String u = unit == null ? "day" : unit.toLowerCase();
        if (!UNITS.contains(u)) throw new IllegalArgumentException("La unidad debe ser day, week o month");
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery(
                        "SELECT to_char(date_trunc('" + u + "', l.loan_date), 'YYYY-MM-DD') AS period, COUNT(*) "
                                + "FROM loans l JOIN loan_status s ON s.id = l.loan_status_id "
                                + "WHERE s.name NOT IN ('REQUESTED', 'CANCELLED') AND l.loan_date >= :from AND l.loan_date < :to "
                                + "GROUP BY 1 ORDER BY 1")
                .setParameter("from", from.atStartOfDay())
                .setParameter("to", to.plusDays(1).atStartOfDay())
                .getResultList();
        return rows.stream().map(r -> new ReportResponse.PeriodCount((String) r[0], ((Number) r[1]).longValue())).toList();
    }

    public List<ReportResponse.TopBook> topBooks(LocalDate from, LocalDate to, int limit) {
        validateRange(from, to);
        int max = Math.min(Math.max(limit, 1), 100);
        return em.createQuery("""
                        SELECT b.id, b.title, COUNT(l) FROM LoanEntity l JOIN l.bookCopy c JOIN c.book b
                        WHERE l.loanStatus.name NOT IN ('REQUESTED', 'CANCELLED')
                          AND l.loanDate >= :from AND l.loanDate < :to
                        GROUP BY b.id, b.title ORDER BY COUNT(l) DESC, b.title ASC
                        """, Object[].class)
                .setParameter("from", from.atStartOfDay()).setParameter("to", to.plusDays(1).atStartOfDay())
                .setMaxResults(max).getResultList().stream()
                .map(r -> new ReportResponse.TopBook((Long) r[0], (String) r[1], (Long) r[2])).toList();
    }

    /** Libros digitales más leídos en el rango (cada lectura y descarga queda registrada al abrir el PDF). */
    public List<ReportResponse.TopDigital> topDigital(LocalDate from, LocalDate to, int limit) {
        validateRange(from, to);
        int max = Math.min(Math.max(limit, 1), 100);
        return em.createQuery("""
                        SELECT b.id, b.title,
                               SUM(CASE WHEN a.type = :read THEN 1 ELSE 0 END),
                               SUM(CASE WHEN a.type = :download THEN 1 ELSE 0 END)
                        FROM DigitalAccessEntity a JOIN a.book b
                        WHERE a.createdAt >= :from AND a.createdAt < :to
                        GROUP BY b.id, b.title
                        ORDER BY SUM(CASE WHEN a.type = :read THEN 1 ELSE 0 END) DESC, b.title ASC
                        """, Object[].class)
                .setParameter("read", DigitalAccessType.READ).setParameter("download", DigitalAccessType.DOWNLOAD)
                .setParameter("from", startOf(from)).setParameter("to", startOf(to.plusDays(1)))
                .setMaxResults(max).getResultList().stream()
                .map(r -> new ReportResponse.TopDigital((Long) r[0], (String) r[1], ((Number) r[2]).longValue(), ((Number) r[3]).longValue()))
                .toList();
    }

    public PaginatedResponse<ReportResponse.OverdueLoan> overdueLoans(int page, int perPage) {
        LocalDateTime now = LocalDateTime.now();
        long total = count(OVERDUE_COUNT, "now", now);
        List<LoanEntity> loans = em.createQuery(OVERDUE_SELECT, LoanEntity.class).setParameter("now", now)
                .setFirstResult((page - 1) * perPage).setMaxResults(perPage).getResultList();
        return PaginatedResponse.of(loans.stream().map(l -> toOverdue(l, now)).toList(), page, perPage, total);
    }

    public ReportResponse.Inventory inventory() {
        Map<String, Long> byStatus = new LinkedHashMap<>();
        Arrays.stream(CopyStatus.values()).forEach(s -> byStatus.put(s.name(), 0L));
        em.createQuery("SELECT c.status, COUNT(c) FROM BookCopyEntity c GROUP BY c.status", Object[].class)
                .getResultList().forEach(r -> byStatus.put(((CopyStatus) r[0]).name(), (Long) r[1]));
        Map<String, Long> byLocation = new LinkedHashMap<>();
        em.createQuery("SELECT COALESCE(l.name, '(sin ubicación)'), COUNT(c) FROM BookCopyEntity c LEFT JOIN c.location l "
                        + "GROUP BY l.name ORDER BY COUNT(c) DESC", Object[].class)
                .getResultList().forEach(r -> byLocation.put((String) r[0], (Long) r[1]));
        return new ReportResponse.Inventory(byStatus.values().stream().mapToLong(Long::longValue).sum(), byStatus, byLocation);
    }

    public List<ReportResponse.FineTotals> fineTotals(LocalDate from, LocalDate to) {
        validateRange(from, to);
        return em.createQuery("""
                        SELECT f.status, COUNT(f), COALESCE(SUM(f.amount), 0) FROM FineEntity f
                        WHERE f.createdAt >= :from AND f.createdAt < :to GROUP BY f.status
                        """, Object[].class)
                .setParameter("from", startOf(from)).setParameter("to", startOf(to.plusDays(1)))
                .getResultList().stream()
                .map(r -> new ReportResponse.FineTotals(((FineStatus) r[0]).name(), (Long) r[1], (BigDecimal) r[2])).toList();
    }

    /**
     * Multas por tipo y estado. PENDING es la deuda vigente (sin filtro de fechas), PAID se filtra por fecha de pago
     * y WAIVED por fecha de emisión.
     */
    public List<ReportResponse.FineBreakdown> fineBreakdown(LocalDate from, LocalDate to) {
        validateRange(from, to);
        return em.createQuery("""
                        SELECT f.type, f.status, COUNT(f), COALESCE(SUM(f.amount), 0) FROM FineEntity f
                        WHERE f.status = :pending
                           OR (f.status = :paid AND f.paidAt >= :from AND f.paidAt < :to)
                           OR (f.status = :waived AND f.createdAt >= :from AND f.createdAt < :to)
                        GROUP BY f.type, f.status ORDER BY f.type, f.status
                        """, Object[].class)
                .setParameter("pending", FineStatus.PENDING).setParameter("paid", FineStatus.PAID)
                .setParameter("waived", FineStatus.WAIVED)
                .setParameter("from", startOf(from)).setParameter("to", startOf(to.plusDays(1)))
                .getResultList().stream()
                .map(r -> new ReportResponse.FineBreakdown(((FineType) r[0]).name(), ((FineStatus) r[1]).name(),
                        (Long) r[2], (BigDecimal) r[3])).toList();
    }

    // ---------- CSV ----------

    public byte[] loansCsv(LocalDate from, LocalDate to) {
        validateRange(from, to);
        List<LoanEntity> loans = em.createQuery("SELECT l FROM LoanEntity l WHERE l.loanDate >= :from AND l.loanDate < :to ORDER BY l.loanDate",
                        LoanEntity.class)
                .setParameter("from", from.atStartOfDay()).setParameter("to", to.plusDays(1).atStartOfDay())
                .setMaxResults(MAX_EXPORT_ROWS).getResultList();
        return CsvWriter.toBytes(
                List.of("Préstamo", "Usuario", "Correo", "Código institucional", "Libro", "Ejemplar", "Fecha préstamo",
                        "Vencimiento", "Devolución", "Estado", "Renovaciones"),
                loans.stream().map(l -> List.of(
                        str(l.getId()), l.getUser().getFirstName() + " " + l.getUser().getLastName(), l.getUser().getEmail(),
                        nz(l.getUser().getInstitutionalCode()), l.getBookCopy().getBook().getTitle(), l.getBookCopy().getCode(),
                        str(l.getLoanDate()), str(l.getDueDate()), str(l.getReturnDate()),
                        l.getLoanStatus().getName(), str(l.getRenewalCount()))).toList());
    }

    public byte[] overdueCsv() {
        LocalDateTime now = LocalDateTime.now();
        List<LoanEntity> loans = em.createQuery(OVERDUE_SELECT, LoanEntity.class).setParameter("now", now)
                .setMaxResults(MAX_EXPORT_ROWS).getResultList();
        return CsvWriter.toBytes(
                List.of("Préstamo", "Usuario", "Correo", "Teléfono", "Libro", "Ejemplar", "Vencimiento", "Días de atraso"),
                loans.stream().map(l -> toOverdue(l, now)).map(o -> List.of(
                        str(o.loanId()), o.userName(), o.email(), nz(o.phone()), o.bookTitle(), o.copyCode(),
                        str(o.dueDate()), str(o.daysOverdue()))).toList());
    }

    public byte[] finesCsv(LocalDate from, LocalDate to) {
        validateRange(from, to);
        List<FineEntity> fines = em.createQuery("SELECT f FROM FineEntity f WHERE f.createdAt >= :from AND f.createdAt < :to ORDER BY f.createdAt",
                        FineEntity.class)
                .setParameter("from", startOf(from)).setParameter("to", startOf(to.plusDays(1)))
                .setMaxResults(MAX_EXPORT_ROWS).getResultList();
        return CsvWriter.toBytes(
                List.of("Multa", "Usuario", "Correo", "Tipo", "Monto", "Estado", "Motivo", "Emitida", "Pagada", "Método de pago", "Referencia"),
                fines.stream().map(f -> List.of(
                        str(f.getId()), f.getUser().getFirstName() + " " + f.getUser().getLastName(), f.getUser().getEmail(),
                        f.getType().name(), f.getAmount().toPlainString(), f.getStatus().name(), nz(f.getReason()),
                        str(f.getCreatedAt()), str(f.getPaidAt()), nz(f.getPaymentMethod()), nz(f.getPaymentReference()))).toList());
    }

    public byte[] inventoryCsv() {
        List<BookCopyEntity> copies = em.createQuery("SELECT c FROM BookCopyEntity c ORDER BY c.code", BookCopyEntity.class)
                .setMaxResults(MAX_EXPORT_ROWS).getResultList();
        return CsvWriter.toBytes(
                List.of("Código", "Libro", "ISBN", "Estado", "Condición", "Ubicación", "Precio", "Adquisición"),
                copies.stream().map(c -> List.of(
                        c.getCode(), c.getBook().getTitle(), nz(c.getBook().getIsbn()), c.getStatus().name(),
                        c.getCondition().name(), c.getLocation() != null ? c.getLocation().getName() : "",
                        c.getPrice() != null ? c.getPrice().toPlainString() : "", str(c.getAcquisitionDate()))).toList());
    }

    // ---------- helpers ----------

    private static final String OVERDUE_WHERE = "WHERE l.loanStatus.name = 'OVERDUE' OR (l.loanStatus.name = 'PENDING' AND l.dueDate < :now)";
    private static final String OVERDUE_SELECT = "SELECT l FROM LoanEntity l " + OVERDUE_WHERE + " ORDER BY l.dueDate ASC";
    private static final String OVERDUE_COUNT = "SELECT COUNT(l) FROM LoanEntity l " + OVERDUE_WHERE;

    private ReportResponse.OverdueLoan toOverdue(LoanEntity l, LocalDateTime now) {
        long days = Math.max(0, ChronoUnit.DAYS.between(l.getDueDate().toLocalDate(), now.toLocalDate()));
        return new ReportResponse.OverdueLoan(l.getId(), l.getUser().getId(),
                l.getUser().getFirstName() + " " + l.getUser().getLastName(), l.getUser().getEmail(), l.getUser().getPhone(),
                l.getBookCopy().getBook().getTitle(), l.getBookCopy().getCode(), l.getDueDate(), days);
    }

    private long count(String jpql) {
        return em.createQuery(jpql, Long.class).getSingleResult();
    }

    private long count(String jpql, String param, Object value) {
        return em.createQuery(jpql, Long.class).setParameter(param, value).getSingleResult();
    }

    private static void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null) throw new IllegalArgumentException("Las fechas 'from' y 'to' son obligatorias");
        if (to.isBefore(from)) throw new IllegalArgumentException("La fecha 'to' no puede ser anterior a 'from'");
        if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS)
            throw new IllegalArgumentException("El rango máximo es de " + MAX_RANGE_DAYS + " días");
    }

    private static Instant startOf(LocalDate d) {
        return d.atStartOfDay(ZoneId.systemDefault()).toInstant();
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}