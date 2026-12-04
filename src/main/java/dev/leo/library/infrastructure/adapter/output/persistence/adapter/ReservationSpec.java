package dev.leo.library.infrastructure.adapter.output.persistence.adapter;

import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.ReservationEntity;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public class ReservationSpec {

    private ReservationSpec() {}

    public static Specification<ReservationEntity> filter(Long userId, Long bookId, ReservationStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (userId != null) predicates.add(cb.equal(root.get("user").get("id"), userId));
            if (bookId != null) predicates.add(cb.equal(root.get("book").get("id"), bookId));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}