package dev.leo.library.application.service;

import dev.leo.library.application.dto.request.FinePayRequest;
import dev.leo.library.application.dto.request.FineRequest;
import dev.leo.library.application.dto.request.FineWaiveRequest;
import dev.leo.library.application.dto.response.FineResponse;
import dev.leo.library.domain.exception.FineNotFoundException;
import dev.leo.library.domain.exception.LoanNotFoundException;
import dev.leo.library.domain.exception.UserNotFoundException;
import dev.leo.library.domain.model.FineStatus;
import dev.leo.library.domain.model.FineType;
import dev.leo.library.domain.model.NotificationType;
import dev.leo.library.domain.port.input.FineUseCase;
import dev.leo.library.infrastructure.adapter.output.persistence.adapter.FineSpec;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.FineEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanPolicyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.FineJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.UserJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class FineService implements FineUseCase {

    private final FineJpaRepository repository;
    private final UserJpaRepository userRepository;
    private final LoanJpaRepository loanRepository;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<FineResponse> findAll(Long userId, FineStatus status, FineType type, int page, int perPage) {
        Page<FineEntity> result = repository.findAll(FineSpec.filter(userId, status, type),
                PageRequest.of(page - 1, perPage, Sort.by("createdAt").descending()));
        return PaginatedResponse.of(result.getContent().stream().map(FineResponse::from).toList(),
                page, perPage, result.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<FineResponse> findMine(Long userId, FineStatus status, int page, int perPage) {
        return findAll(userId, status, null, page, perPage);
    }

    @Override
    public BigDecimal pendingDebt(Long userId) {
        return repository.sumPendingByUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public FineResponse findById(Long id) {
        return FineResponse.from(findEntityById(id));
    }

    @Override
    @Transactional
    public FineResponse create(FineRequest dto, Long registeredById) {
        UserEntity user = userRepository.findById(dto.userId()).orElseThrow(() -> new UserNotFoundException(dto.userId()));
        LoanEntity loan = loanRepository.findById(dto.loanId()).orElseThrow(() -> new LoanNotFoundException(dto.loanId()));
        validateLoanCanBeFined(user, loan, dto.type());
        return FineResponse.from(registerFine(user, loan, dto.type(), dto.amount(), dto.reason()));
    }

    @Override
    @Transactional
    public void pay(Long id, FinePayRequest dto, Long registeredById) {
        FineEntity fine = findEntityById(id);
        requirePending(fine);
        fine.setStatus(FineStatus.PAID);
        fine.setPaidAt(Instant.now());
        fine.setPaymentMethod(dto.paymentMethod());
        fine.setPaymentReference(dto.paymentReference());
        fine.setResolvedBy(userRepository.getReferenceById(registeredById));
        repository.save(fine);
    }

    @Override
    @Transactional
    public void waive(Long id, FineWaiveRequest dto, Long registeredById) {
        FineEntity fine = findEntityById(id);
        requirePending(fine);
        fine.setStatus(FineStatus.WAIVED);
        fine.setReason(dto.reason());
        fine.setPaidAt(Instant.now());
        fine.setResolvedBy(userRepository.getReferenceById(registeredById));
        repository.save(fine);
    }

    /** Registra una multa PENDING. */
    @Transactional
    public FineEntity registerFine(UserEntity user, LoanEntity loan, FineType type, BigDecimal amount, String reason) {
        FineEntity fine = repository.save(FineEntity.builder()
                .user(user).loan(loan).type(type).amount(amount)
                .status(FineStatus.PENDING).reason(reason).build());
        notificationService.notify(user, NotificationType.FINE_ISSUED, "Nueva multa registrada",
                "Se registró una multa de " + amount.toPlainString() + (reason != null ? " (" + reason + ")" : "")
                        + ". Debes regularizarla para solicitar nuevos préstamos.");
        return fine;
    }

    /** Genera la multa por atraso si el préstamo se devuelve después de su fecha de vencimiento. */
    @Transactional
    public FineEntity chargeOverdueIfLate(LoanEntity loan, LoanPolicyEntity policy) {
        if (loan.getReturnDate() == null || loan.getDueDate() == null) return null;
        long daysLate = ChronoUnit.DAYS.between(loan.getDueDate().toLocalDate(), loan.getReturnDate().toLocalDate());
        if (daysLate <= 0 || policy.getFinePerDay() == null || policy.getFinePerDay().signum() <= 0) return null;
        BigDecimal amount = policy.getFinePerDay().multiply(BigDecimal.valueOf(daysLate));
        return registerFine(loan.getUser(), loan, FineType.OVERDUE, amount,
                "Devolución con " + daysLate + " día(s) de atraso");
    }

    /** Lanza excepción si el usuario tiene deuda pendiente superior al límite permitido por su política. */
    public void assertNoBlockingDebt(Long userId, BigDecimal maxAllowed) {
        BigDecimal debt = repository.sumPendingByUserId(userId);
        BigDecimal limit = maxAllowed != null ? maxAllowed : BigDecimal.ZERO;
        if (debt != null && debt.compareTo(limit) > 0)
            throw new IllegalStateException("El usuario tiene multas pendientes por " + debt.toPlainString()
                    + ". Debe regularizarlas antes de realizar un nuevo préstamo");
    }

    /** Solo se multa por préstamos reales del propio usuario: entregados y no repetidos para el mismo tipo de atraso. */
    private void validateLoanCanBeFined(UserEntity user, LoanEntity loan, FineType type) {
        if (!loan.getUser().getId().equals(user.getId()))
            throw new IllegalArgumentException("El préstamo seleccionado no pertenece al usuario");
        String status = loan.getLoanStatus().getName();
        if ("REQUESTED".equals(status) || "CANCELLED".equals(status))
            throw new IllegalStateException("No se puede multar un préstamo que nunca se entregó (estado: " + status.toLowerCase() + ")");
        if (type == FineType.OVERDUE && repository.existsByLoanIdAndType(loan.getId(), FineType.OVERDUE))
            throw new IllegalStateException("Ya existe una multa por atraso para este préstamo");
    }

    private FineEntity findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new FineNotFoundException(id));
    }

    private void requirePending(FineEntity fine) {
        if (fine.getStatus() != FineStatus.PENDING)
            throw new IllegalStateException("La multa ya fue resuelta (" + fine.getStatus() + ")");
    }
}