package dev.leo.library.application.service;

import dev.leo.library.domain.model.FineStatus;
import dev.leo.library.domain.model.FineType;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.FineEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanPolicyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.FineJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.UserJpaRepository;
import dev.leo.library.application.dto.request.FinePayRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FineServiceTest {

    @Mock private FineJpaRepository repository;
    @Mock private UserJpaRepository userRepository;
    @Mock private LoanJpaRepository loanRepository;
    @Mock private NotificationService notificationService;
    @InjectMocks private FineService service;

    private UserEntity user;
    private LoanPolicyEntity policy;

    @BeforeEach
    void setUp() {
        user = UserEntity.builder().id(1L).firstName("Ana").lastName("Perez").email("ana@u.edu").build();
        policy = LoanPolicyEntity.defaults();
        policy.setFinePerDay(new BigDecimal("2.00"));
    }

    @Test
    void chargeOverdueIfLate_createsFine_daysLateTimesRate() {
        LocalDateTime due = LocalDateTime.now().minusDays(5);
        LoanEntity loan = LoanEntity.builder().id(9L).user(user).dueDate(due).returnDate(LocalDateTime.now()).build();
        when(repository.save(any(FineEntity.class))).thenAnswer(i -> i.getArgument(0));

        FineEntity fine = service.chargeOverdueIfLate(loan, policy);

        assertThat(fine).isNotNull();
        assertThat(fine.getType()).isEqualTo(FineType.OVERDUE);
        assertThat(fine.getAmount()).isEqualByComparingTo("10.00");
        assertThat(fine.getStatus()).isEqualTo(FineStatus.PENDING);
        verify(notificationService).notify(eq(user), any(), any(), any());
    }

    @Test
    void chargeOverdueIfLate_returnsNull_whenReturnedOnTime() {
        LoanEntity loan = LoanEntity.builder().id(9L).user(user)
                .dueDate(LocalDateTime.now().plusDays(1)).returnDate(LocalDateTime.now()).build();

        assertThat(service.chargeOverdueIfLate(loan, policy)).isNull();
        verify(repository, never()).save(any());
    }

    @Test
    void chargeOverdueIfLate_returnsNull_whenRateIsZero() {
        policy.setFinePerDay(BigDecimal.ZERO);
        LoanEntity loan = LoanEntity.builder().id(9L).user(user)
                .dueDate(LocalDateTime.now().minusDays(3)).returnDate(LocalDateTime.now()).build();

        assertThat(service.chargeOverdueIfLate(loan, policy)).isNull();
    }

    @Test
    void assertNoBlockingDebt_throws_whenDebtExceedsLimit() {
        when(repository.sumPendingByUserId(1L)).thenReturn(new BigDecimal("5.00"));

        assertThatThrownBy(() -> service.assertNoBlockingDebt(1L, BigDecimal.ZERO))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void assertNoBlockingDebt_passes_whenDebtEqualsLimit() {
        when(repository.sumPendingByUserId(1L)).thenReturn(new BigDecimal("5.00"));

        service.assertNoBlockingDebt(1L, new BigDecimal("5.00"));
    }

    @Test
    void pay_marksFinePaid() {
        FineEntity fine = FineEntity.builder().id(3L).user(user).amount(BigDecimal.TEN).status(FineStatus.PENDING).build();
        when(repository.findById(3L)).thenReturn(Optional.of(fine));
        when(userRepository.getReferenceById(7L)).thenReturn(UserEntity.builder().id(7L).build());

        service.pay(3L, new FinePayRequest("CASH", "R-1"), 7L);

        ArgumentCaptor<FineEntity> captor = ArgumentCaptor.forClass(FineEntity.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(FineStatus.PAID);
        assertThat(captor.getValue().getPaidAt()).isNotNull();
    }

    @Test
    void pay_throws_whenAlreadyResolved() {
        FineEntity fine = FineEntity.builder().id(3L).user(user).amount(BigDecimal.TEN).status(FineStatus.PAID).build();
        when(repository.findById(3L)).thenReturn(Optional.of(fine));

        assertThatThrownBy(() -> service.pay(3L, new FinePayRequest("CASH", null), 7L))
                .isInstanceOf(IllegalStateException.class);
    }

    // ── multa manual: solo sobre préstamos reales del usuario ────────────────

    private LoanEntity loanOf(UserEntity owner, String status) {
        var copy = dev.leo.library.infrastructure.adapter.output.persistence.entity.BookCopyEntity.builder()
                .book(dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity.builder().title("Algoritmos").build()).build();
        return LoanEntity.builder().id(20L).user(owner).bookCopy(copy)
                .loanStatus(dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanStatusEntity.builder().name(status).build())
                .build();
    }

    private dev.leo.library.application.dto.request.FineRequest request(FineType type) {
        return new dev.leo.library.application.dto.request.FineRequest(1L, 20L, type, new BigDecimal("15.00"), "Etiqueta dañada");
    }

    @Test
    void create_throws_whenLoanBelongsToAnotherUser() {
        UserEntity other = UserEntity.builder().id(2L).build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(loanRepository.findById(20L)).thenReturn(Optional.of(loanOf(other, "RETURNED")));

        assertThatThrownBy(() -> service.create(request(FineType.OTHER), 7L)).isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_throws_whenLoanWasNeverDelivered() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(loanRepository.findById(20L)).thenReturn(Optional.of(loanOf(user, "REQUESTED")));

        assertThatThrownBy(() -> service.create(request(FineType.OTHER), 7L)).isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_throws_whenOverdueFineAlreadyExistsForLoan() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(loanRepository.findById(20L)).thenReturn(Optional.of(loanOf(user, "RETURNED")));
        when(repository.existsByLoanIdAndType(20L, FineType.OVERDUE)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(FineType.OVERDUE), 7L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void create_savesFine_whenLoanIsTheUsersAndWasDelivered() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(loanRepository.findById(20L)).thenReturn(Optional.of(loanOf(user, "RETURNED")));
        when(repository.save(any(FineEntity.class))).thenAnswer(i -> i.getArgument(0));

        service.create(request(FineType.OTHER), 7L);

        verify(repository).save(any(FineEntity.class));
    }
}