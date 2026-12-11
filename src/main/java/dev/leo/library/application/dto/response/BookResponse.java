package dev.leo.library.application.dto.response;

import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public record BookResponse(
        Long id,
        String title,
        String isbn,
        String description,
        Integer publicationYear,
        Integer pages,
        String language,
        Long publisherId,
        String publisher,
        String coverUrl,
        Long authorId,
        String authorName,
        List<AuthorInfo> authors,
        Long categoryId,
        String categoryName,
        boolean active,
        boolean digital,
        boolean allowDownload,
        String digitalFileName,
        Long digitalSizeBytes,
        Instant createdAt,
        Instant updatedAt
) {
    public record AuthorInfo(Long id, String name) {}

    public static BookResponse from(BookEntity b) {
        List<AuthorInfo> authors = new ArrayList<>();
        authors.add(new AuthorInfo(b.getAuthor().getId(), b.getAuthor().getFirstName() + " " + b.getAuthor().getLastName()));
        b.getCoAuthors().stream()
                .sorted(Comparator.comparing(a -> a.getLastName() + a.getFirstName()))
                .forEach(a -> authors.add(new AuthorInfo(a.getId(), a.getFirstName() + " " + a.getLastName())));
        return new BookResponse(
                b.getId(), b.getTitle(), b.getIsbn(), b.getDescription(),
                b.getPublicationYear(), b.getPages(), b.getLanguage(),
                b.getPublisher() != null ? b.getPublisher().getId() : null,
                b.getPublisher() != null ? b.getPublisher().getName() : null,
                b.getCoverUrl(),
                b.getAuthor().getId(),
                authors.stream().map(AuthorInfo::name).collect(Collectors.joining(", ")),
                authors,
                b.getCategory().getId(),
                b.getCategory().getName(),
                b.isActive(),
                b.isDigital(), b.isAllowDownload(), b.getDigitalFileName(), b.getDigitalSizeBytes(),
                b.getCreatedAt(), b.getUpdatedAt()
        );
    }
}
