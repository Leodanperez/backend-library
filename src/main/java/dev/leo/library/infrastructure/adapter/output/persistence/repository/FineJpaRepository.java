package dev.leo.library.infrastructure.adapter.output.persistence.repository;

import dev.leo.library.domain.model.FineStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.FineEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;

public interface FineJpaRepository extends JpaRepository<FineEntity, Long>, JpaSpecificationExecutor<FineEntity> {

    @Query("SELECT COALESCE(SUM(f.amount), 0) FROM FineEntity f WHERE f.user.id = :userId AND f.status = :status")
    BigDecimal sumAmountByUserIdAndStatus(@Param("userId") Long userId, @Param("status") FineStatus status);

    default BigDecimal sumPendingByUserId(Long userId) {
        BigDecimal sum = sumAmountByUserIdAndStatus(userId, FineStatus.PENDING);
        return sum != null ? sum : BigDecimal.ZERO;
    }

    boolean existsByLoanIdAndType(Long loanId, dev.leo.library.domain.model.FineType type);
}