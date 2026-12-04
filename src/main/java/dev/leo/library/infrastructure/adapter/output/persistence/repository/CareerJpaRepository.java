package dev.leo.library.infrastructure.adapter.output.persistence.repository;

import dev.leo.library.infrastructure.adapter.output.persistence.entity.CareerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CareerJpaRepository extends JpaRepository<CareerEntity, Long>, JpaSpecificationExecutor<CareerEntity> {
    boolean existsByCode(String code);
    boolean existsByFacultyId(Long facultyId);
}