package dev.leo.library.infrastructure.adapter.output.persistence.repository;

import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.ReservationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationJpaRepository extends JpaRepository<ReservationEntity, Long>, JpaSpecificationExecutor<ReservationEntity> {

    Optional<ReservationEntity> findFirstByBookIdAndStatusOrderByCreatedAtAsc(Long bookId, ReservationStatus status);

    Optional<ReservationEntity> findFirstByBookCopyIdAndUserIdAndStatus(Long bookCopyId, Long userId, ReservationStatus status);

    boolean existsByUserIdAndBookIdAndStatusIn(Long userId, Long bookId, Collection<ReservationStatus> statuses);

    long countByUserIdAndStatusIn(Long userId, Collection<ReservationStatus> statuses);

    long countByBookIdAndStatusAndCreatedAtBefore(Long bookId, ReservationStatus status, Instant createdAt);

    List<ReservationEntity> findByStatusAndExpiresAtBefore(ReservationStatus status, Instant date);
}