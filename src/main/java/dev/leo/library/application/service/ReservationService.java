package dev.leo.library.application.service;

import dev.leo.library.application.dto.response.ReservationResponse;
import dev.leo.library.domain.exception.BookNotFoundException;
import dev.leo.library.domain.exception.ReservationNotFoundException;
import dev.leo.library.domain.exception.UserNotFoundException;
import dev.leo.library.domain.model.CopyStatus;
import dev.leo.library.domain.model.NotificationType;
import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.domain.port.input.ReservationUseCase;
import dev.leo.library.infrastructure.adapter.output.persistence.adapter.ReservationSpec;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookCopyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.ReservationEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.BookCopyJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.BookJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.ReservationJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.UserJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationService implements ReservationUseCase {

    private static final List<ReservationStatus> OPEN = List.of(ReservationStatus.WAITING, ReservationStatus.READY);
    private static final List<CopyStatus> IN_CIRCULATION = List.of(CopyStatus.AVAILABLE, CopyStatus.LOANED, CopyStatus.RESERVED);

    private final ReservationJpaRepository repository;
    private final UserJpaRepository userRepository;
    private final BookJpaRepository bookRepository;
    private final BookCopyJpaRepository bookCopyRepository;
    private final LoanJpaRepository loanRepository;
    private final LoanPolicyService policyService;
    private final FineService fineService;
    private final NotificationService notificationService;

    @Value("${app.reservations.pickup-hours:48}")
    private long pickupHours;

    @Value("${app.reservations.max-active-per-user:3}")
    private int maxActivePerUser;

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<ReservationResponse> findAll(Long userId, Long bookId, ReservationStatus status, int page, int perPage) {
        Page<ReservationEntity> result = repository.findAll(ReservationSpec.filter(userId, bookId, status),
                PageRequest.of(page - 1, perPage, Sort.by("createdAt").descending()));
        return PaginatedResponse.of(result.getContent().stream().map(this::toResponse).toList(),
                page, perPage, result.getTotalElements());
    }

    @Override
    @Transactional
    public ReservationResponse create(Long bookId, Long userId) {
        UserEntity user = userRepository.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
        BookEntity book = bookRepository.findById(bookId).orElseThrow(() -> new BookNotFoundException(bookId));
        if (!book.isActive())
            throw new IllegalStateException("El libro no está disponible en el catálogo");
        fineService.assertNoBlockingDebt(userId, policyService.getPolicyFor(user.getRole()).getMaxPendingFine());
        if (repository.existsByUserIdAndBookIdAndStatusIn(userId, bookId, OPEN))
            throw new IllegalStateException("Ya tienes una reserva activa para este libro");
        if (loanRepository.existsActiveRequestByUserAndBook(userId, bookId))
            throw new IllegalStateException("Ya tienes este libro prestado o solicitado");
        if (repository.countByUserIdAndStatusIn(userId, OPEN) >= maxActivePerUser)
            throw new IllegalStateException("Alcanzaste el máximo de reservas activas (" + maxActivePerUser + ")");
        // Un libro sin ejemplares registrados todavía sí admite reserva: el primero de la cola recibe el primer
        // ejemplar que se registre. Si tiene ejemplares pero todos están perdidos o dañados, no hay nada que esperar.
        if (bookCopyRepository.countByBookIdAndStatusIn(bookId, IN_CIRCULATION) == 0 && bookCopyRepository.countByBookId(bookId) > 0)
            throw new IllegalStateException("Todos los ejemplares de este libro están perdidos o dañados, por lo que no se puede reservar por ahora");
        if (loanRepository.countAvailableCopiesByBookId(bookId) > 0)
            throw new IllegalStateException("Hay ejemplares disponibles, solicita el préstamo directamente");
        ReservationEntity saved = repository.save(ReservationEntity.builder()
                .user(user).book(book).status(ReservationStatus.WAITING).build());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void cancelByUser(Long id, Long userId) {
        ReservationEntity reservation = findEntityById(id);
        if (!reservation.getUser().getId().equals(userId))
            throw new IllegalStateException("No tienes permiso para cancelar esta reserva");
        cancelReservation(reservation);
    }

    @Override
    @Transactional
    public void cancel(Long id) {
        cancelReservation(findEntityById(id));
    }

    /**
     * Si hay reservas en espera para el libro del ejemplar, lo aparta (RESERVED) para el primero de la cola.
     * @return true si el ejemplar quedó apartado.
     */
    @Transactional
    public boolean assignCopyToNextInQueue(BookCopyEntity copy) {
        if (copy.getStatus() != CopyStatus.AVAILABLE) return false;
        return repository.findFirstByBookIdAndStatusOrderByCreatedAtAsc(copy.getBook().getId(), ReservationStatus.WAITING)
                .map(next -> {
                    Instant now = Instant.now();
                    next.setStatus(ReservationStatus.READY);
                    next.setBookCopy(copy);
                    next.setReadyAt(now);
                    next.setExpiresAt(now.plus(pickupHours, ChronoUnit.HOURS));
                    copy.setStatus(CopyStatus.RESERVED);
                    bookCopyRepository.save(copy);
                    repository.save(next);
                    notificationService.notify(next.getUser(), NotificationType.RESERVATION_READY, "Tu reserva está lista",
                            "El libro \"" + copy.getBook().getTitle() + "\" ya está disponible para ti. Tienes " + pickupHours
                                    + " horas para solicitarlo.");
                    return true;
                }).orElse(false);
    }

    /**
     * Si el ejemplar está apartado para este usuario, cierra la reserva y libera el ejemplar para su préstamo.
     * @return true si el usuario tenía la reserva READY de ese ejemplar.
     */
    @Transactional
    public boolean fulfillReservation(BookCopyEntity copy, Long userId) {
        return repository.findFirstByBookCopyIdAndUserIdAndStatus(copy.getId(), userId, ReservationStatus.READY)
                .map(reservation -> {
                    reservation.setStatus(ReservationStatus.FULFILLED);
                    repository.save(reservation);
                    copy.setStatus(CopyStatus.AVAILABLE);
                    bookCopyRepository.save(copy);
                    return true;
                }).orElse(false);
    }

    /** Vence las reservas READY que no fueron retiradas a tiempo y libera sus ejemplares. */
    @Transactional
    public int expireReadyReservations() {
        List<ReservationEntity> expired = repository.findByStatusAndExpiresAtBefore(ReservationStatus.READY, Instant.now());
        expired.forEach(r -> {
            r.setStatus(ReservationStatus.EXPIRED);
            repository.save(r);
            notificationService.notify(r.getUser(), NotificationType.RESERVATION_EXPIRED, "Reserva vencida",
                    "Tu reserva de \"" + r.getBook().getTitle() + "\" venció porque no se retiró a tiempo.");
            releaseCopy(r);
        });
        if (!expired.isEmpty()) log.info("Se vencieron {} reserva(s) no retirada(s)", expired.size());
        return expired.size();
    }

    private void cancelReservation(ReservationEntity reservation) {
        if (!OPEN.contains(reservation.getStatus()))
            throw new IllegalStateException("La reserva ya está en estado: " + reservation.getStatus());
        boolean wasReady = reservation.getStatus() == ReservationStatus.READY;
        reservation.setStatus(ReservationStatus.CANCELLED);
        repository.save(reservation);
        if (wasReady) releaseCopy(reservation);
    }

    private void releaseCopy(ReservationEntity reservation) {
        BookCopyEntity copy = reservation.getBookCopy();
        if (copy == null || copy.getStatus() != CopyStatus.RESERVED) return;
        copy.setStatus(CopyStatus.AVAILABLE);
        bookCopyRepository.save(copy);
        assignCopyToNextInQueue(copy);
    }

    private ReservationEntity findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new ReservationNotFoundException(id));
    }

    private ReservationResponse toResponse(ReservationEntity r) {
        Long position = r.getStatus() == ReservationStatus.WAITING
                ? repository.countByBookIdAndStatusAndCreatedAtBefore(r.getBook().getId(), ReservationStatus.WAITING, r.getCreatedAt()) + 1
                : null;
        return ReservationResponse.from(r, position);
    }
}