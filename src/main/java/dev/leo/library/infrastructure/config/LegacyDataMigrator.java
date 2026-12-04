package dev.leo.library.infrastructure.config;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Migra a relaciones los textos libres que existían antes (books.publisher y books_copy.location).
 * Es idempotente: solo toca filas que aún no tienen la relación asignada, y no hace nada si
 * la columna legada ya no existe.
 */
@Component
@Order(0)
@Slf4j
public class LegacyDataMigrator implements ApplicationRunner {

    @PersistenceContext
    private EntityManager em;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (columnExists("books", "publisher") && columnExists("books", "publisher_id")) {
            int created = em.createNativeQuery("""
                    INSERT INTO publishers (name, active, created_at, updated_at)
                    SELECT DISTINCT ON (LOWER(TRIM(b.publisher))) TRIM(b.publisher), true, now(), now()
                    FROM books b
                    WHERE b.publisher_id IS NULL AND b.publisher IS NOT NULL AND TRIM(b.publisher) <> ''
                      AND NOT EXISTS (SELECT 1 FROM publishers p WHERE LOWER(p.name) = LOWER(TRIM(b.publisher)))
                    """).executeUpdate();
            int linked = em.createNativeQuery("""
                    UPDATE books SET publisher_id = p.id
                    FROM publishers p
                    WHERE books.publisher_id IS NULL AND books.publisher IS NOT NULL
                      AND LOWER(TRIM(books.publisher)) = LOWER(p.name)
                    """).executeUpdate();
            if (created + linked > 0) log.info("Migración de editoriales: {} creadas, {} libros vinculados", created, linked);
        }
        if (columnExists("books_copy", "location") && columnExists("books_copy", "location_id")) {
            int created = em.createNativeQuery("""
                    INSERT INTO locations (name, active, created_at, updated_at)
                    SELECT DISTINCT ON (LOWER(TRIM(c.location))) TRIM(c.location), true, now(), now()
                    FROM books_copy c
                    WHERE c.location_id IS NULL AND c.location IS NOT NULL AND TRIM(c.location) <> ''
                      AND NOT EXISTS (SELECT 1 FROM locations l WHERE LOWER(l.name) = LOWER(TRIM(c.location)))
                    """).executeUpdate();
            int linked = em.createNativeQuery("""
                    UPDATE books_copy SET location_id = l.id
                    FROM locations l
                    WHERE books_copy.location_id IS NULL AND books_copy.location IS NOT NULL
                      AND LOWER(TRIM(books_copy.location)) = LOWER(l.name)
                    """).executeUpdate();
            if (created + linked > 0) log.info("Migración de ubicaciones: {} creadas, {} ejemplares vinculados", created, linked);
        }
    }

    private boolean columnExists(String table, String column) {
        Number n = (Number) em.createNativeQuery("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = current_schema() AND table_name = :t AND column_name = :c
                """).setParameter("t", table).setParameter("c", column).getSingleResult();
        return n.intValue() > 0;
    }
}