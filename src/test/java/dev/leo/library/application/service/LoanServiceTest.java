package dev.leo.library.application.service;

import dev.leo.library.application.dto.request.LoanRequest;
import dev.leo.library.application.dto.request.LoanRequestDto;
import dev.leo.library.application.dto.response.LoanSummaryResponse;
import dev.leo.library.domain.exception.BookCopyNotFoundException;
import dev.leo.library.domain.exception.LoanNotFoundException;
import dev.leo.library.domain.model.CopyStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookCopyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanStatusEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.BookCopyJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanStatusJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock private LoanJpaRepository loanRepository;
    @Mock private BookCopyJpaRepository bookCopyRepository;
    @Mock private LoanStatusJpaRepository loanStatusRepository;
    @Mock private UserService userService;
    @Mock private LoanPolicyService policyService;
    @Mock private FineService fineService;
    @Mock private ReservationService reservationService;
    @Mock private NotificationService notificationService;
    @InjectMocks private LoanService service;

    private BookCopyEntity copy;
    private UserEntity user;
    private LoanStatusEntity requestedStatus, pendingStatus, returnedStatus, cancelledStatus, overdueStatus;
    private LoanEntity loan;
    private LoanRequest request;

    @BeforeEach
    void setUp() {
        lenient().when(policyService.getPolicyFor(any()))
                .thenReturn(dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanPolicyEntity.defaults());
        BookEntity book = BookEntity.builder().id(10L).active(true).build();
        copy = BookCopyEntity.builder().id(1L).code("COPY-001").status(CopyStatus.AVAILABLE).book(book).build();
        user = UserEntity.builder().id(1L).email("john@example.com").active(true).build();

        requestedStatus  = LoanStatusEntity.builder().id(5L).name("REQUESTED").build();
        pendingStatus    = LoanStatusEntity.builder().id(1L).name("PENDING").build();
        returnedStatus   = LoanStatusEntity.builder().id(2L).name("RETURNED").build();
        cancelledStatus  = LoanStatusEntity.builder().id(3L).name("CANCELLED").build();
        overdueStatus    = LoanStatusEntity.builder().id(4L).name("OVERDUE").build();

        loan = LoanEntity.builder()
                .id(1L).bookCopy(copy).user(user).loanStatus(pendingStatus)
                .loanDate(LocalDateTime.now()).dueDate(LocalDateTime.now().plusDays(14))
                .renewalCount(0).build();

        request = new LoanRequest(1L, 1L, null, LocalDateTime.now().plusDays(14), null, null, null);
    }

    // ── findAll ──────────────────────────────────────────────────────────────

    @Test
    void findAll_returnsPagedResponse() {
        when(loanRepository.findAllLoans(isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(loan)));

        PaginatedResponse<LoanSummaryResponse> result = service.findAll(null, null, null, null, 1, 10);

        assertThat(result.data()).hasSize(1);
        assertThat(result.total()).isEqualTo(1);
    }

    // ── findById ─────────────────────────────────────────────────────────────

    @Test
    void findEntityById_returnsLoan_whenExists() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        LoanEntity result = service.findEntityById(1L);

        assertThat(result.getId()).isEqualTo(1L);
    }

    @Test
    void findById_returnsLoanSummaryResponse_whenExists() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        LoanSummaryResponse result = service.findById(1L);

        assertThat(result.id()).isEqualTo(1L);
    }

    @Test
    void findById_throwsLoanNotFoundException_whenNotFound() {
        when(loanRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L))
                .isInstanceOf(LoanNotFoundException.class);
    }

    // ── requestLoan ──────────────────────────────────────────────────────────

    @Test
    void requestLoan_createsLoan_whenCopyAvailable() {
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(14), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(loanRepository.existsActiveRequestByUserAndBook(anyLong(), anyLong())).thenReturn(false);
        when(userService.findEntityById(1L)).thenReturn(user);
        when(loanStatusRepository.findByName("REQUESTED")).thenReturn(Optional.of(requestedStatus));
        when(loanRepository.save(any(LoanEntity.class))).thenReturn(loan);

        service.requestLoan(dto, 1L);

        verify(loanRepository).save(any(LoanEntity.class));
        verify(bookCopyRepository, never()).save(any());
    }

    @Test
    void requestLoan_throwsIllegalStateException_whenDuplicateActiveRequest() {
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(14), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(loanRepository.existsActiveRequestByUserAndBook(anyLong(), anyLong())).thenReturn(true);

        assertThatThrownBy(() -> service.requestLoan(dto, 1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Ya tienes una solicitud activa");
    }

    @Test
    void requestLoan_throwsIllegalStateException_whenCopyNotAvailable() {
        copy.setStatus(CopyStatus.LOANED);
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(14), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));

        assertThatThrownBy(() -> service.requestLoan(dto, 1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no está disponible para préstamo");
    }

    // ── approveLoan ──────────────────────────────────────────────────────────

    @Test
    void approveLoan_setsLoanedStatus_andMarksCopyAsLoaned() {
        loan.setLoanStatus(requestedStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanStatusRepository.findByName("PENDING")).thenReturn(Optional.of(pendingStatus));
        when(loanRepository.save(loan)).thenReturn(loan);

        service.approveLoan(1L, 99L);

        assertThat(loan.getLoanStatus().getName()).isEqualTo("PENDING");
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.LOANED);
        verify(bookCopyRepository).save(copy);
    }

    @Test
    void approveLoan_throwsIllegalStateException_whenNotInRequestedStatus() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.approveLoan(1L, 99L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Solo se pueden aprobar solicitudes en estado SOLICITADO");
    }

    @Test
    void approveLoan_throwsIllegalStateException_whenCopyNoLongerAvailable() {
        loan.setLoanStatus(requestedStatus);
        copy.setStatus(CopyStatus.LOANED);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.approveLoan(1L, 99L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ya no está disponible");
    }

    // ── save ─────────────────────────────────────────────────────────────────

    @Test
    void save_createsLoan_whenCopyIsAvailable() {
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(userService.findEntityById(1L)).thenReturn(user);
        when(loanStatusRepository.findByName("PENDING")).thenReturn(Optional.of(pendingStatus));
        when(loanRepository.save(any(LoanEntity.class))).thenReturn(loan);

        service.save(request);

        verify(bookCopyRepository).save(copy);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.LOANED);
    }

    @Test
    void save_throwsIllegalStateException_whenCopyNotAvailable() {
        copy.setStatus(CopyStatus.LOANED);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));

        assertThatThrownBy(() -> service.save(request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no está disponible para préstamo");
    }

    @Test
    void save_throwsBookCopyNotFoundException_whenCopyNotFound() {
        when(bookCopyRepository.findById(99L)).thenReturn(Optional.empty());
        LoanRequest badRequest = new LoanRequest(99L, 1L, null, LocalDateTime.now().plusDays(7), null, null, null);

        assertThatThrownBy(() -> service.save(badRequest))
                .isInstanceOf(BookCopyNotFoundException.class);
    }

    // ── returnLoan ───────────────────────────────────────────────────────────

    @Test
    void returnLoan_setsReturnedStatus_andFreesTheCopy() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanStatusRepository.findByName("RETURNED")).thenReturn(Optional.of(returnedStatus));
        when(loanRepository.save(loan)).thenReturn(loan);

        service.returnLoan(1L, null);

        assertThat(loan.getLoanStatus().getName()).isEqualTo("RETURNED");
        assertThat(loan.getReturnDate()).isNotNull();
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
        verify(bookCopyRepository).save(copy);
    }

    @Test
    void returnLoan_throwsIllegalStateException_whenAlreadyReturned() {
        loan.setLoanStatus(returnedStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.returnLoan(1L, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ya fue devuelto");
    }

    @Test
    void returnLoan_throwsIllegalStateException_whenCancelled() {
        loan.setLoanStatus(cancelledStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.returnLoan(1L, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No se puede devolver un préstamo cancelado");
    }

    // ── renewLoan ────────────────────────────────────────────────────────────

    @Test
    void renewLoan_extendsDueDate_andIncrementsRenewalCount() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);
        LocalDateTime originalDue = loan.getDueDate();

        service.renewLoan(1L, 7);

        assertThat(loan.getDueDate()).isEqualTo(originalDue.plusDays(7));
        assertThat(loan.getRenewalCount()).isEqualTo(1);
    }

    @Test
    void renewLoan_resetsStatusToPending_whenOverdue() {
        loan.setLoanStatus(overdueStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanStatusRepository.findByName("PENDING")).thenReturn(Optional.of(pendingStatus));
        when(loanRepository.save(loan)).thenReturn(loan);

        service.renewLoan(1L, 7);

        assertThat(loan.getLoanStatus().getName()).isEqualTo("PENDING");
    }

    @Test
    void renewLoan_throwsIllegalStateException_whenMaxRenewalsReached() {
        loan.setRenewalCount(3);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.renewLoan(1L, 7))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("máximo de renovaciones");
    }

    @Test
    void renewLoan_throwsIllegalStateException_whenReturned() {
        loan.setLoanStatus(returnedStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.renewLoan(1L, 7))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void renewLoan_throwsIllegalStateException_whenCancelled() {
        loan.setLoanStatus(cancelledStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.renewLoan(1L, 7))
                .isInstanceOf(IllegalStateException.class);
    }

    // ── cancelLoan ───────────────────────────────────────────────────────────

    @Test
    void cancelLoan_setsCancelledStatus_andFreesTheCopy() {
        copy.setStatus(CopyStatus.LOANED);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanStatusRepository.findByName("CANCELLED")).thenReturn(Optional.of(cancelledStatus));
        when(loanRepository.save(loan)).thenReturn(loan);

        service.cancelLoan(1L);

        assertThat(loan.getLoanStatus().getName()).isEqualTo("CANCELLED");
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
        verify(bookCopyRepository).save(copy);
    }

    @Test
    void cancelLoan_throwsIllegalStateException_whenAlreadyCancelled() {
        loan.setLoanStatus(cancelledStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.cancelLoan(1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ya se encuentra en estado");
    }

    @Test
    void cancelLoan_throwsIllegalStateException_whenAlreadyReturned() {
        loan.setLoanStatus(returnedStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.cancelLoan(1L))
                .isInstanceOf(IllegalStateException.class);
    }

    // ── cancelLoanByStudent ──────────────────────────────────────────────────

    @Test
    void cancelLoanByStudent_cancelsSolicitud_whenOwnerAndRequested() {
        loan.setLoanStatus(requestedStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanStatusRepository.findByName("CANCELLED")).thenReturn(Optional.of(cancelledStatus));
        when(loanRepository.save(loan)).thenReturn(loan);

        service.cancelLoanByStudent(1L, 1L);

        assertThat(loan.getLoanStatus().getName()).isEqualTo("CANCELLED");
        verify(bookCopyRepository, never()).save(any());
    }

    @Test
    void cancelLoanByStudent_throwsIllegalStateException_whenNotOwner() {
        loan.setLoanStatus(requestedStatus);
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.cancelLoanByStudent(1L, 99L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No tienes permiso");
    }

    @Test
    void cancelLoanByStudent_throwsIllegalStateException_whenNotRequested() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.cancelLoanByStudent(1L, 1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Solo puedes cancelar solicitudes en estado SOLICITADO");
    }

    // ── delete ───────────────────────────────────────────────────────────────

    @Test
    void delete_callsRepositoryDelete_whenFound() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        service.delete(1L);

        verify(loanRepository).delete(loan);
    }

    // ── políticas y multas ───────────────────────────────────────────────────

    @Test
    void requestLoan_throws_whenUserHasOverdueLoans() {
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(7), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(userService.findEntityById(1L)).thenReturn(user);
        when(loanRepository.countOverdueByUserId(1L)).thenReturn(1L);

        assertThatThrownBy(() -> service.requestLoan(dto, 1L)).isInstanceOf(IllegalStateException.class);
        verify(loanRepository, never()).save(any(LoanEntity.class));
    }

    @Test
    void requestLoan_throws_whenMaxActiveLoansReached() {
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(7), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(userService.findEntityById(1L)).thenReturn(user);
        when(loanRepository.countActiveByUserId(1L)).thenReturn(3L);

        assertThatThrownBy(() -> service.requestLoan(dto, 1L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void requestLoan_throws_whenDueDateExceedsPolicyDays() {
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(60), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(userService.findEntityById(1L)).thenReturn(user);

        assertThatThrownBy(() -> service.requestLoan(dto, 1L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requestLoan_throws_whenAcademicStatusNotActive() {
        user.setAcademicStatus(dev.leo.library.domain.model.AcademicStatus.WITHDRAWN);
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(7), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(userService.findEntityById(1L)).thenReturn(user);

        assertThatThrownBy(() -> service.requestLoan(dto, 1L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void returnLoan_chargesOverdueFineAndAssignsQueue() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanStatusRepository.findByName("RETURNED")).thenReturn(Optional.of(returnedStatus));

        service.returnLoan(1L, null);

        verify(fineService).chargeOverdueIfLate(eq(loan), any());
        verify(reservationService).assignCopyToNextInQueue(copy);
    }

    @Test
    void reportLost_usesCopyPriceAndMarksCopyLost() {
        copy.setPrice(new java.math.BigDecimal("50.00"));
        LoanStatusEntity lost = LoanStatusEntity.builder().id(9L).name("LOST").build();
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));
        when(loanStatusRepository.findByName("LOST")).thenReturn(Optional.of(lost));

        service.reportLost(1L, null, "Se perdió");

        assertThat(copy.getStatus()).isEqualTo(CopyStatus.LOST);
        verify(fineService).registerFine(eq(user), eq(loan), eq(dev.leo.library.domain.model.FineType.LOST),
                eq(new java.math.BigDecimal("50.00")), any());
    }

    @Test
    void reportLost_throws_whenNoAmountAndNoPrice() {
        when(loanRepository.findById(1L)).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> service.reportLost(1L, null, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requestLoan_throws_whenBookIsDeactivated() {
        copy.getBook().setActive(false);
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(7), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));

        assertThatThrownBy(() -> service.requestLoan(dto, 1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("desactivado");
        verify(loanRepository, never()).save(any(LoanEntity.class));
    }

    @Test
    void save_throws_whenBookIsDeactivated() {
        copy.getBook().setActive(false);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));

        assertThatThrownBy(() -> service.save(request)).isInstanceOf(IllegalStateException.class);
        verify(loanRepository, never()).save(any(LoanEntity.class));
    }

    // ── un ejemplar solo admite una solicitud pendiente ───────────────────────

    @Test
    void requestLoan_throws_whenCopyWasAlreadyRequestedByAnotherUser() {
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(7), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(loanRepository.existsByBookCopyIdAndLoanStatus_Name(1L, "REQUESTED")).thenReturn(true);

        assertThatThrownBy(() -> service.requestLoan(dto, 1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ya fue solicitado");
        verify(loanRepository, never()).save(any(LoanEntity.class));
    }

    @Test
    void requestLoanFromCatalog_throws_whenCopyWasAlreadyRequestedByAnotherUser() {
        LoanRequestDto dto = new LoanRequestDto(1L, LocalDateTime.now().plusDays(7), null);
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(loanRepository.existsByBookCopyIdAndLoanStatus_Name(1L, "REQUESTED")).thenReturn(true);

        assertThatThrownBy(() -> service.requestLoanFromCatalog(10L, dto, 1L)).isInstanceOf(IllegalStateException.class);
        verify(loanRepository, never()).save(any(LoanEntity.class));
    }

    @Test
    void save_throws_whenCopyHasAPendingRequest() {
        when(bookCopyRepository.findById(1L)).thenReturn(Optional.of(copy));
        when(loanRepository.existsByBookCopyIdAndLoanStatus_Name(1L, "REQUESTED")).thenReturn(true);

        assertThatThrownBy(() -> service.save(request)).isInstanceOf(IllegalStateException.class);
    }
}