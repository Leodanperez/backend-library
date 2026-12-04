package dev.leo.library.application.service;

import dev.leo.library.domain.model.CopyStatus;
import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookCopyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanPolicyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.ReservationEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock private ReservationJpaRepository repository;
    @Mock private UserJpaRepository userRepository;
    @Mock private BookJpaRepository bookRepository;
    @Mock private BookCopyJpaRepository bookCopyRepository;
    @Mock private LoanJpaRepository loanRepository;
    @Mock private LoanPolicyService policyService;
    @Mock private FineService fineService;
    @Mock private NotificationService notificationService;
    @InjectMocks private ReservationService service;

    private UserEntity user;
    private BookEntity book;
    private BookCopyEntity copy;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "pickupHours", 48L);
        ReflectionTestUtils.setField(service, "maxActivePerUser", 3);
        user = UserEntity.builder().id(1L).firstName("Ana").lastName("Perez").email("ana@u.edu").build();
        book = BookEntity.builder().id(10L).title("Algoritmos").active(true).build();
        copy = BookCopyEntity.builder().id(5L).code("C-1").book(book).status(CopyStatus.AVAILABLE).build();
    }

    private void stubCreateHappyPath() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));
        when(policyService.getPolicyFor(any())).thenReturn(LoanPolicyEntity.defaults());
    }

    @Test
    void create_throws_whenCopiesAreAvailable() {
        stubCreateHappyPath();
        when(bookCopyRepository.countByBookIdAndStatusIn(eq(10L), any())).thenReturn(1L);
        when(loanRepository.countAvailableCopiesByBookId(10L)).thenReturn(2L);

        assertThatThrownBy(() -> service.create(10L, 1L)).isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_throws_whenAlreadyReserved() {
        stubCreateHappyPath();
        when(repository.existsByUserIdAndBookIdAndStatusIn(eq(1L), eq(10L), any())).thenReturn(true);

        assertThatThrownBy(() -> service.create(10L, 1L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void create_savesWaitingReservation_whenNoCopiesAvailable() {
        stubCreateHappyPath();
        when(bookCopyRepository.countByBookIdAndStatusIn(eq(10L), any())).thenReturn(1L);
        when(loanRepository.countAvailableCopiesByBookId(10L)).thenReturn(0L);
        when(repository.save(any(ReservationEntity.class))).thenAnswer(i -> {
            ReservationEntity r = i.getArgument(0);
            r.setId(1L);
            r.setCreatedAt(java.time.Instant.now());
            return r;
        });

        var response = service.create(10L, 1L);

        assertThat(response.status()).isEqualTo(ReservationStatus.WAITING);
        assertThat(response.queuePosition()).isEqualTo(1L);
    }

    @Test
    void assignCopyToNextInQueue_marksReadyAndReservesCopy() {
        ReservationEntity next = ReservationEntity.builder().id(2L).user(user).book(book).status(ReservationStatus.WAITING).build();
        when(repository.findFirstByBookIdAndStatusOrderByCreatedAtAsc(10L, ReservationStatus.WAITING)).thenReturn(Optional.of(next));

        boolean assigned = service.assignCopyToNextInQueue(copy);

        assertThat(assigned).isTrue();
        assertThat(next.getStatus()).isEqualTo(ReservationStatus.READY);
        assertThat(next.getBookCopy()).isSameAs(copy);
        assertThat(next.getExpiresAt()).isAfter(next.getReadyAt());
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.RESERVED);
        verify(notificationService).notify(eq(user), any(), any(), any());
    }

    @Test
    void assignCopyToNextInQueue_doesNothing_whenQueueEmpty() {
        when(repository.findFirstByBookIdAndStatusOrderByCreatedAtAsc(10L, ReservationStatus.WAITING)).thenReturn(Optional.empty());

        assertThat(service.assignCopyToNextInQueue(copy)).isFalse();
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
    }

    @Test
    void fulfillReservation_releasesCopyForTheHolder() {
        copy.setStatus(CopyStatus.RESERVED);
        ReservationEntity ready = ReservationEntity.builder().id(2L).user(user).book(book).bookCopy(copy).status(ReservationStatus.READY).build();
        when(repository.findFirstByBookCopyIdAndUserIdAndStatus(5L, 1L, ReservationStatus.READY)).thenReturn(Optional.of(ready));

        assertThat(service.fulfillReservation(copy, 1L)).isTrue();
        assertThat(ready.getStatus()).isEqualTo(ReservationStatus.FULFILLED);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
    }

    @Test
    void fulfillReservation_returnsFalse_forAnotherUser() {
        copy.setStatus(CopyStatus.RESERVED);
        when(repository.findFirstByBookCopyIdAndUserIdAndStatus(5L, 99L, ReservationStatus.READY)).thenReturn(Optional.empty());

        assertThat(service.fulfillReservation(copy, 99L)).isFalse();
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.RESERVED);
    }

    @Test
    void cancelByUser_throws_whenNotOwner() {
        ReservationEntity r = ReservationEntity.builder().id(2L).user(user).book(book).status(ReservationStatus.WAITING).build();
        when(repository.findById(2L)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> service.cancelByUser(2L, 99L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cancel_readyReservation_passesCopyToNextInQueue() {
        copy.setStatus(CopyStatus.RESERVED);
        ReservationEntity ready = ReservationEntity.builder().id(2L).user(user).book(book).bookCopy(copy).status(ReservationStatus.READY).build();
        UserEntity other = UserEntity.builder().id(2L).email("b@u.edu").firstName("B").lastName("C").build();
        ReservationEntity next = ReservationEntity.builder().id(3L).user(other).book(book).status(ReservationStatus.WAITING).build();
        when(repository.findById(2L)).thenReturn(Optional.of(ready));
        when(repository.findFirstByBookIdAndStatusOrderByCreatedAtAsc(10L, ReservationStatus.WAITING)).thenReturn(Optional.of(next));

        service.cancel(2L);

        assertThat(ready.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(next.getStatus()).isEqualTo(ReservationStatus.READY);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.RESERVED);
    }

    @Test
    void create_throws_whenAllCopiesAreLostOrDamaged() {
        stubCreateHappyPath();
        when(bookCopyRepository.countByBookIdAndStatusIn(eq(10L), any())).thenReturn(0L);
        when(bookCopyRepository.countByBookId(10L)).thenReturn(2L);

        assertThatThrownBy(() -> service.create(10L, 1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("perdidos o dañados");
        verify(repository, never()).save(any());
    }

    @Test
    void create_savesWaitingReservation_whenBookHasNoCopiesYet() {
        stubCreateHappyPath();
        when(bookCopyRepository.countByBookIdAndStatusIn(eq(10L), any())).thenReturn(0L);
        when(bookCopyRepository.countByBookId(10L)).thenReturn(0L);
        when(repository.save(any(ReservationEntity.class))).thenAnswer(i -> {
            ReservationEntity r = i.getArgument(0);
            r.setId(1L);
            r.setCreatedAt(java.time.Instant.now());
            return r;
        });

        var response = service.create(10L, 1L);

        assertThat(response.status()).isEqualTo(ReservationStatus.WAITING);
        assertThat(response.queuePosition()).isEqualTo(1L);
    }
}