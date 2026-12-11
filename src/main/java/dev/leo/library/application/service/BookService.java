package dev.leo.library.application.service;

import dev.leo.library.application.dto.request.BookRequest;
import dev.leo.library.application.dto.response.BookCatalogResponse;
import dev.leo.library.application.dto.response.BookDetailResponse;
import dev.leo.library.application.dto.response.BookResponse;
import dev.leo.library.application.dto.response.BookCopyResponse;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.domain.exception.BookNotFoundException;
import dev.leo.library.domain.model.CopyStatus;
import dev.leo.library.domain.port.output.DigitalFileStoragePort;
import dev.leo.library.shared.tx.TransactionHooks;
import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.domain.port.input.BookUseCase;
import dev.leo.library.infrastructure.adapter.output.persistence.adapter.BookSpec;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookCopyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.AuthorEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.PublisherEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.BookCopyJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.BookJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BookService implements BookUseCase {

    private final BookJpaRepository repository;
    private final BookCopyJpaRepository bookCopyRepository;
    private final LoanJpaRepository loanRepository;
    private final AuthorService authorService;
    private final PublisherService publisherService;
    private final DigitalFileStoragePort digitalStorage;
    private final dev.leo.library.infrastructure.adapter.output.persistence.repository.ReservationJpaRepository reservationRepository;

    private PublisherEntity resolvePublisher(Long publisherId) {
        return publisherId == null ? null : publisherService.findEntityById(publisherId);
    }

    private Set<AuthorEntity> resolveCoAuthors(BookRequest dto) {
        Set<AuthorEntity> result = new HashSet<>();
        if (dto.coAuthorIds() == null) return result;
        dto.coAuthorIds().stream()
                .filter(id -> id != null && !id.equals(dto.authorId()))
                .distinct()
                .forEach(id -> result.add(authorService.findEntityById(id)));
        return result;
    }
    private final CategoryService categoryService;

    @Override
    public List<SelectItem> findAllForSelect() {
        return repository.findAll(Sort.by("title").ascending()).stream()
                .filter(BookEntity::isActive)
                .map(b -> new SelectItem(b.getId(), b.getTitle()))
                .toList();
    }

    @Override
    public PaginatedResponse<BookResponse> findAll(String q, Long authorId, Long categoryId, String language, Boolean active, int page, int perPage) {
        Page<BookEntity> result = repository.findAll(
                BookSpec.filter(q, authorId, categoryId, language, active),
                PageRequest.of(page - 1, perPage, Sort.by("title").ascending())
        );
        return PaginatedResponse.of(result.getContent().stream().map(BookResponse::from).toList(), page, perPage, result.getTotalElements());
    }

    @Override
    public PaginatedResponse<BookCatalogResponse> searchCatalog(String q, Long authorId, Long categoryId, String language, Boolean digital, int page, int perPage) {
        Page<BookEntity> result = repository.findAll(
                BookSpec.filter(q, authorId, categoryId, language, true, digital),
                PageRequest.of(page - 1, perPage, Sort.by("title").ascending())
        );
        List<Long> ids = result.getContent().stream().map(BookEntity::getId).toList();
        Set<Long> availableIds = ids.isEmpty() ? Set.of() : repository.findBookIdsWithAvailableCopies(ids);
        List<BookCatalogResponse> mapped = result.getContent().stream()
                .map(b -> BookCatalogResponse.from(BookResponse.from(b), availableIds.contains(b.getId()))).toList();
        return PaginatedResponse.of(mapped, page, perPage, result.getTotalElements());
    }

    @Override
    public BookDetailResponse detailCatalog(Long id, Long userId) {
        BookEntity book = findEntityById(id);
        List<BookCopyEntity> copies = bookCopyRepository.findByBookId(id);
        List<Long> copyIds = copies.stream().map(BookCopyEntity::getId).toList();
        Set<Long> requestedIds = copyIds.isEmpty() ? Set.of() : new HashSet<>(loanRepository.findRequestedCopyIds(copyIds));
        List<BookCopyResponse> copyResponses = copies.stream().map(BookCopyResponse::from).toList();
        boolean requestedByMe = userId != null && loanRepository.existsActiveRequestByUserAndBook(userId, id);

        // Reserva activa del usuario: si está lista (READY), su ejemplar apartado debe poder pedirse.
        Set<Long> reservedForMe = new HashSet<>();
        String myReservationStatus = null;
        if (userId != null) {
            for (BookCopyEntity c : copies) {
                if (c.getStatus() == CopyStatus.RESERVED
                        && reservationRepository.findFirstByBookCopyIdAndUserIdAndStatus(c.getId(), userId, ReservationStatus.READY).isPresent()) {
                    reservedForMe.add(c.getId());
                }
            }
            if (!reservedForMe.isEmpty()) myReservationStatus = ReservationStatus.READY.name();
            else if (reservationRepository.existsByUserIdAndBookIdAndStatusIn(userId, id, List.of(ReservationStatus.WAITING)))
                myReservationStatus = ReservationStatus.WAITING.name();
        }
        return BookDetailResponse.from(BookResponse.from(book), copyResponses, requestedIds, requestedByMe, myReservationStatus, reservedForMe);
    }

    @Override
    public Set<Long> findAvailableBookIds(List<Long> bookIds) {
        return repository.findBookIdsWithAvailableCopies(bookIds);
    }

    public BookEntity findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new BookNotFoundException(id));
    }

    @Override
    public BookResponse findById(Long id) {
        return BookResponse.from(findEntityById(id));
    }

    @Override
    @Transactional
    public BookResponse save(BookRequest dto) {
        if (dto.isbn() != null && repository.existsByIsbn(dto.isbn()))
            throw new IllegalStateException("El ISBN ya está registrado: " + dto.isbn());
        return BookResponse.from(repository.save(BookEntity.builder()
                .title(dto.title()).isbn(dto.isbn()).description(dto.description())
                .publicationYear(dto.publicationYear()).pages(dto.pages())
                .language(dto.language()).publisher(resolvePublisher(dto.publisherId())).coverUrl(dto.coverUrl())
                .author(authorService.findEntityById(dto.authorId()))
                .coAuthors(resolveCoAuthors(dto))
                .category(categoryService.findEntityById(dto.categoryId()))
                .active(true).build()));
    }

    @Override
    @Transactional
    public void update(Long id, BookRequest dto) {
        BookEntity book = findEntityById(id);
        if (dto.isbn() != null && !dto.isbn().equals(book.getIsbn()) && repository.existsByIsbn(dto.isbn()))
            throw new IllegalStateException("El ISBN ya está registrado: " + dto.isbn());
        book.setTitle(dto.title()); book.setIsbn(dto.isbn()); book.setDescription(dto.description());
        book.setPublicationYear(dto.publicationYear()); book.setPages(dto.pages());
        book.setLanguage(dto.language()); book.setPublisher(resolvePublisher(dto.publisherId())); book.setCoverUrl(dto.coverUrl());
        book.setAuthor(authorService.findEntityById(dto.authorId()));
        book.setCoAuthors(resolveCoAuthors(dto));
        book.setCategory(categoryService.findEntityById(dto.categoryId()));
        repository.save(book);
    }

    @Override
    @Transactional
    public void activate(Long id) {
        BookEntity book = findEntityById(id);
        book.setActive(true);
        repository.save(book);
    }

    @Override
    @Transactional
    public void deactivate(Long id) {
        BookEntity book = findEntityById(id);
        book.setActive(false);
        repository.save(book);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        BookEntity book = findEntityById(id);
        String digitalKey = book.getDigitalFileKey();
        repository.delete(book);
        if (digitalKey != null) TransactionHooks.afterCommit(() -> digitalStorage.delete(digitalKey));
    }
}
