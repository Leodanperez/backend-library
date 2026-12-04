package dev.leo.library.infrastructure.adapter.output.persistence.repository;

import dev.leo.library.domain.model.UserRole;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanPolicyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LoanPolicyJpaRepository extends JpaRepository<LoanPolicyEntity, Long> {
    Optional<LoanPolicyEntity> findByRole(UserRole role);
}