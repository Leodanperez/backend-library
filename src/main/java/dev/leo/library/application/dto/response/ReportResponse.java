package dev.leo.library.application.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/** Respuestas de los reportes administrativos. */
public final class ReportResponse {

    private ReportResponse() {}

    public record Dashboard(
            long activeUsers,
            long activeBooks,
            long totalCopies,
            Map<String, Long> copiesByStatus,
            long activeLoans,
            long overdueLoans,
            long pendingRequests,
            long loansLast30Days,
            long waitingReservations,
            long readyReservations,
            long pendingFinesCount,
            BigDecimal pendingFinesAmount
    ) {}

    public record PeriodCount(String period, long loans) {}

    public record TopBook(Long bookId, String title, long loans) {}

    public record OverdueLoan(Long loanId, Long userId, String userName, String email, String phone,
                              String bookTitle, String copyCode, LocalDateTime dueDate, long daysOverdue) {}

    public record Inventory(long totalCopies, Map<String, Long> byStatus, Map<String, Long> byLocation) {}

    public record FineTotals(String status, long count, BigDecimal amount) {}
}