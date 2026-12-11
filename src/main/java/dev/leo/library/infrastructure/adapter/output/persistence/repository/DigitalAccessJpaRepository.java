package dev.leo.library.infrastructure.adapter.output.persistence.repository;

import dev.leo.library.domain.model.DigitalAccessType;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.DigitalAccessEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DigitalAccessJpaRepository extends JpaRepository<DigitalAccessEntity, Long> {

    long countByBookIdAndType(Long bookId, DigitalAccessType type);
}
