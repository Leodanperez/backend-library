package dev.leo.library.infrastructure.adapter.input.scheduler;

import dev.leo.library.application.service.NotificationService;
import dev.leo.library.domain.model.NotificationType;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DueReminderScheduler {

    private final LoanJpaRepository loanRepository;
    private final NotificationService notificationService;

    @Value("${app.loans.reminder-days:2}")
    private int reminderDays;

    // Todos los días a las 08:00: avisa de los préstamos que vencen en los próximos días
    @Scheduled(cron = "0 0 8 * * *")
    @Transactional
    public void sendDueSoonReminders() {
        LocalDateTime now = LocalDateTime.now();
        List<LoanEntity> loans = loanRepository.findByLoanStatus_NameAndReminderSentFalseAndDueDateBetween(
                "PENDING", now, now.plusDays(reminderDays));
        loans.forEach(loan -> {
            notificationService.notify(loan.getUser(), NotificationType.LOAN_DUE_SOON, "Tu préstamo vence pronto",
                    "El préstamo de \"" + loan.getBookCopy().getBook().getTitle() + "\" vence el "
                            + loan.getDueDate().toLocalDate() + ". Devuélvelo o solicita una renovación.");
            loan.setReminderSent(true);
        });
        if (!loans.isEmpty()) {
            loanRepository.saveAll(loans);
            log.info("Se enviaron {} recordatorio(s) de vencimiento", loans.size());
        }
    }
}