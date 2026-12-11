package dev.leo.library.infrastructure.adapter.output.persistence.adapter;

import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.AuthorEntity;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import java.util.ArrayList;
import java.util.List;

public class BookSpec {
    private BookSpec() {}

    public static Specification<BookEntity> filter(String q, Long authorId, Long categoryId, String language, Boolean active) {
        return filter(q, authorId, categoryId, language, active, null);
    }

    /** digital: true solo libros con edición digital (PDF), false solo los que no la tienen, null todos. */
    public static Specification<BookEntity> filter(String q, Long authorId, Long categoryId, String language, Boolean active, Boolean digital) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), like),
                        cb.like(cb.lower(root.get("isbn")), like),
                        cb.like(cb.lower(root.join("publisher", JoinType.LEFT).get("name")), like)
                ));
            }
            if (authorId != null) {
                Subquery<Long> coAuthored = query.subquery(Long.class);
                Root<BookEntity> sub = coAuthored.from(BookEntity.class);
                Join<BookEntity, AuthorEntity> co = sub.join("coAuthors");
                coAuthored.select(sub.get("id")).where(cb.equal(sub.get("id"), root.get("id")), cb.equal(co.get("id"), authorId));
                predicates.add(cb.or(cb.equal(root.get("author").get("id"), authorId), cb.exists(coAuthored)));
            }
            if (categoryId != null) predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            if (language != null && !language.isBlank())
                predicates.add(cb.like(cb.lower(root.get("language")), "%" + language.toLowerCase() + "%"));
            if (digital != null)
                predicates.add(digital ? cb.isNotNull(root.get("digitalFileKey")) : cb.isNull(root.get("digitalFileKey")));
            if (active != null)     predicates.add(cb.equal(root.get("active"), active));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
