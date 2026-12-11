package dev.leo.library.infrastructure.adapter.output.persistence.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "books", indexes = {
    @Index(name = "idx_book_author_id", columnList = "author_id"),
    @Index(name = "idx_book_category_id", columnList = "category_id")
})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EqualsAndHashCode(of = "id")
public class BookEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "title", length = 200, nullable = false)
    private String title;

    @Column(name = "isbn", length = 20, unique = true)
    private String isbn;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "publication_year")
    private Integer publicationYear;

    @Column(name = "pages")
    private Integer pages;

    @Column(name = "language", length = 50)
    private String language;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "publisher_id")
    private PublisherEntity publisher;

    @Column(name = "cover_url", length = 500)
    private String coverUrl;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id", nullable = false)
    private AuthorEntity author;

    /** Coautores adicionales al autor principal ({@link #author}). */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "book_co_authors",
            joinColumns = @JoinColumn(name = "book_id"),
            inverseJoinColumns = @JoinColumn(name = "author_id"))
    @Builder.Default
    private java.util.Set<AuthorEntity> coAuthors = new java.util.HashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private CategoryEntity category;

    @Column(name = "active", nullable = false)
    private boolean active;

    /** Edición digital (PDF). Nombre interno en el almacenamiento; null si el libro no tiene versión digital. */
    @Column(name = "digital_file_key", length = 80)
    private String digitalFileKey;

    @Column(name = "digital_file_name", length = 255)
    private String digitalFileName;

    @Column(name = "digital_size_bytes")
    private Long digitalSizeBytes;

    @Column(name = "digital_uploaded_at")
    private Instant digitalUploadedAt;

    /** Si es false el PDF solo se puede leer en línea. */
    @Builder.Default
    @Column(name = "allow_download", nullable = false, columnDefinition = "boolean default false")
    private boolean allowDownload = false;

    public boolean isDigital() {
        return digitalFileKey != null;
    }

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
