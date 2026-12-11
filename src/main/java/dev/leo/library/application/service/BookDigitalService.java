package dev.leo.library.application.service;

import dev.leo.library.application.dto.response.DigitalFile;
import dev.leo.library.application.dto.response.DigitalInfoResponse;
import dev.leo.library.domain.exception.BookNotFoundException;
import dev.leo.library.domain.exception.DigitalNotFoundException;
import dev.leo.library.domain.exception.DownloadNotAllowedException;
import dev.leo.library.domain.model.DigitalAccessType;
import dev.leo.library.domain.port.output.DigitalFileStoragePort;
import dev.leo.library.domain.port.output.DigitalFileStoragePort.StoredFile;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.BookEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.DigitalAccessEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.BookJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.DigitalAccessJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.UserJpaRepository;
import dev.leo.library.shared.tx.TransactionHooks;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;

/** Edición digital (PDF) de un libro: subir, reemplazar, quitar, ajustar la descarga y servir la lectura. */
@Service
@RequiredArgsConstructor
public class BookDigitalService {

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_NAME = 255;

    private final BookJpaRepository bookRepository;
    private final UserJpaRepository userRepository;
    private final DigitalAccessJpaRepository accessRepository;
    private final DigitalFileStoragePort storage;

    @Value("${app.storage.max-pdf-mb:50}")
    private long maxMegabytes;

    @Transactional(readOnly = true)
    public DigitalInfoResponse info(Long bookId) {
        return toInfo(findBook(bookId));
    }

    /**
     * Guarda el PDF como edición digital del libro (reemplaza el anterior si lo había).
     * Se valida el contenido real (cabecera «%PDF-»), no solo el nombre ni el tipo que declara el cliente.
     */
    @Transactional
    public DigitalInfoResponse upload(Long bookId, String originalName, InputStream content, boolean allowDownload) {
        BookEntity book = findBook(bookId);

        PushbackInputStream in = new PushbackInputStream(content, PDF_MAGIC.length);
        try {
            byte[] head = in.readNBytes(PDF_MAGIC.length);
            if (!Arrays.equals(head, PDF_MAGIC)) throw new IllegalArgumentException("El archivo no es un PDF válido");
            in.unread(head);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo enviado", e);
        }

        StoredFile stored = storage.store(in, maxMegabytes * 1024 * 1024);
        String previousKey = book.getDigitalFileKey();

        book.setDigitalFileKey(stored.key());
        book.setDigitalFileName(displayName(originalName));
        book.setDigitalSizeBytes(stored.sizeBytes());
        book.setDigitalUploadedAt(Instant.now());
        book.setAllowDownload(allowDownload);
        bookRepository.save(book);

        // Si la transacción se revierte el archivo nuevo queda huérfano; si se confirma, el anterior sobra.
        TransactionHooks.afterRollback(() -> storage.delete(stored.key()));
        if (previousKey != null) TransactionHooks.afterCommit(() -> storage.delete(previousKey));
        return toInfo(book);
    }

    @Transactional
    public DigitalInfoResponse updateSettings(Long bookId, boolean allowDownload) {
        BookEntity book = requireDigital(findBook(bookId));
        book.setAllowDownload(allowDownload);
        return toInfo(bookRepository.save(book));
    }

    @Transactional
    public void remove(Long bookId) {
        BookEntity book = requireDigital(findBook(bookId));
        String key = book.getDigitalFileKey();
        book.setDigitalFileKey(null);
        book.setDigitalFileName(null);
        book.setDigitalSizeBytes(null);
        book.setDigitalUploadedAt(null);
        book.setAllowDownload(false);
        bookRepository.save(book);
        TransactionHooks.afterCommit(() -> storage.delete(key));
    }

    /**
     * Abre el PDF para leerlo (o descargarlo) y deja registrado el acceso.
     *
     * @param staff el personal de biblioteca puede abrir libros desactivados y descargar siempre.
     */
    @Transactional
    public DigitalFile open(Long bookId, Long userId, boolean download, boolean staff) {
        BookEntity book = requireDigital(findBook(bookId));
        if (!book.isActive() && !staff) throw new DigitalNotFoundException(bookId);
        if (download && !book.isAllowDownload() && !staff) throw new DownloadNotAllowedException();

        Resource resource = storage.load(book.getDigitalFileKey());
        if (!resource.exists()) throw new DigitalNotFoundException(bookId);

        accessRepository.save(DigitalAccessEntity.builder()
                .book(book)
                .user(userRepository.getReferenceById(userId))
                .type(download ? DigitalAccessType.DOWNLOAD : DigitalAccessType.READ)
                .build());
        return new DigitalFile(resource, book.getDigitalFileName(), book.getDigitalSizeBytes());
    }

    private BookEntity findBook(Long bookId) {
        return bookRepository.findById(bookId).orElseThrow(() -> new BookNotFoundException(bookId));
    }

    private BookEntity requireDigital(BookEntity book) {
        if (!book.isDigital()) throw new DigitalNotFoundException(book.getId());
        return book;
    }

    private DigitalInfoResponse toInfo(BookEntity book) {
        if (!book.isDigital()) return new DigitalInfoResponse(false, null, null, false, null, 0, 0);
        return new DigitalInfoResponse(true, book.getDigitalFileName(), book.getDigitalSizeBytes(), book.isAllowDownload(),
                book.getDigitalUploadedAt(),
                accessRepository.countByBookIdAndType(book.getId(), DigitalAccessType.READ),
                accessRepository.countByBookIdAndType(book.getId(), DigitalAccessType.DOWNLOAD));
    }

    /** Nombre para mostrar: sin rutas ni caracteres de control, con extensión .pdf y longitud acotada. */
    static String displayName(String original) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) name = "libro.pdf";
        if (!name.toLowerCase().endsWith(".pdf")) name += ".pdf";
        return name.length() <= MAX_NAME ? name : name.substring(0, MAX_NAME - 4) + ".pdf";
    }
}
