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
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.BookJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.DigitalAccessJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookDigitalServiceTest {

    @Mock private BookJpaRepository bookRepository;
    @Mock private UserJpaRepository userRepository;
    @Mock private DigitalAccessJpaRepository accessRepository;
    @Mock private DigitalFileStoragePort storage;
    @InjectMocks private BookDigitalService service;

    private BookEntity book;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "maxMegabytes", 50L);
        book = BookEntity.builder().id(7L).title("Algoritmos").active(true).build();
    }

    private static InputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private void withDigital(boolean allowDownload) {
        book.setDigitalFileKey("11111111-1111-1111-1111-111111111111.pdf");
        book.setDigitalFileName("algoritmos.pdf");
        book.setDigitalSizeBytes(2048L);
        book.setAllowDownload(allowDownload);
    }

    // ── subir ────────────────────────────────────────────────────────────────

    @Test
    void upload_storesTheValidPdfAndKeepsDownloadOffByDefault() {
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(storage.store(any(InputStream.class), anyLong())).thenReturn(new StoredFile("22222222-2222-2222-2222-222222222222.pdf", 900));
        when(bookRepository.save(book)).thenReturn(book);

        DigitalInfoResponse info = service.upload(7L, "C:\\fakepath\\Mi libro.pdf", stream("%PDF-1.7 datos"), false);

        assertThat(info.present()).isTrue();
        assertThat(info.fileName()).isEqualTo("Mi libro.pdf");
        assertThat(info.sizeBytes()).isEqualTo(900);
        assertThat(info.allowDownload()).isFalse();
        verify(storage).store(any(InputStream.class), eq50Megabytes());
    }

    private static long eq50Megabytes() {
        return org.mockito.ArgumentMatchers.eq(50L * 1024 * 1024);
    }

    @Test
    void upload_passesTheWholeFileToTheStorageIncludingTheHeader() throws Exception {
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);
        ArgumentCaptor<InputStream> captured = ArgumentCaptor.forClass(InputStream.class);
        when(storage.store(captured.capture(), anyLong())).thenAnswer(invocation -> {
            byte[] all = ((InputStream) invocation.getArgument(0)).readAllBytes();
            assertThat(new String(all, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-1.7 datos");
            return new StoredFile("22222222-2222-2222-2222-222222222222.pdf", all.length);
        });

        service.upload(7L, "a.pdf", stream("%PDF-1.7 datos"), true);
    }

    @Test
    void upload_rejectsAFileThatIsNotReallyAPdfEvenIfNamedPdf() {
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));

        assertThatThrownBy(() -> service.upload(7L, "ejecutable.pdf", stream("MZ\u0090 no soy un pdf"), false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("no es un PDF");
        verifyNoInteractions(storage);
    }

    @Test
    void upload_rejectsAnEmptyContent() {
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));

        assertThatThrownBy(() -> service.upload(7L, "vacio.pdf", stream(""), false)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(storage);
    }

    @Test
    void upload_throwsWhenTheBookDoesNotExist() {
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.upload(99L, "a.pdf", stream("%PDF-"), false)).isInstanceOf(BookNotFoundException.class);
    }

    @Test
    void upload_replacingDeletesThePreviousFileAfterCommit() {
        withDigital(false);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(storage.store(any(InputStream.class), anyLong())).thenReturn(new StoredFile("33333333-3333-3333-3333-333333333333.pdf", 10));
        when(bookRepository.save(book)).thenReturn(book);

        service.upload(7L, "nuevo.pdf", stream("%PDF-2"), false);

        // sin transacción activa en la prueba, "después de confirmar" se ejecuta de inmediato
        verify(storage).delete("11111111-1111-1111-1111-111111111111.pdf");
        assertThat(book.getDigitalFileKey()).isEqualTo("33333333-3333-3333-3333-333333333333.pdf");
    }

    @Test
    void displayName_removesPathsAndControlCharactersAndEnsuresPdfExtension() {
        assertThat(BookDigitalService.displayName("../../etc/passwd")).isEqualTo("passwd.pdf");
        assertThat(BookDigitalService.displayName("C:\\Users\\ana\\tesis.PDF")).isEqualTo("tesis.PDF");
        assertThat(BookDigitalService.displayName("lib\u0000ro\n.pdf")).isEqualTo("libro.pdf");
        assertThat(BookDigitalService.displayName("   ")).isEqualTo("libro.pdf");
        assertThat(BookDigitalService.displayName(null)).isEqualTo("libro.pdf");
        assertThat(BookDigitalService.displayName("x".repeat(400))).hasSize(255).endsWith(".pdf");
    }

    // ── ajustes y borrado ────────────────────────────────────────────────────

    @Test
    void updateSettings_togglesDownload() {
        withDigital(false);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        DigitalInfoResponse info = service.updateSettings(7L, true);

        assertThat(info.allowDownload()).isTrue();
    }

    @Test
    void updateSettings_throwsWhenTheBookHasNoDigitalEdition() {
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));

        assertThatThrownBy(() -> service.updateSettings(7L, true)).isInstanceOf(DigitalNotFoundException.class);
    }

    @Test
    void remove_clearsTheEditionAndDeletesTheFile() {
        withDigital(true);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);

        service.remove(7L);

        assertThat(book.isDigital()).isFalse();
        assertThat(book.isAllowDownload()).isFalse();
        verify(storage).delete("11111111-1111-1111-1111-111111111111.pdf");
    }

    // ── lectura ──────────────────────────────────────────────────────────────

    @Test
    void open_returnsTheFileAndLogsAReadByTheUser() {
        withDigital(false);
        UserEntity reader = UserEntity.builder().id(3L).build();
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(storage.load(book.getDigitalFileKey())).thenReturn(new ByteArrayResource("%PDF-".getBytes(StandardCharsets.US_ASCII)));
        when(userRepository.getReferenceById(3L)).thenReturn(reader);

        DigitalFile file = service.open(7L, 3L, false, false);

        assertThat(file.fileName()).isEqualTo("algoritmos.pdf");
        ArgumentCaptor<DigitalAccessEntity> access = ArgumentCaptor.forClass(DigitalAccessEntity.class);
        verify(accessRepository).save(access.capture());
        assertThat(access.getValue().getType()).isEqualTo(DigitalAccessType.READ);
        assertThat(access.getValue().getUser()).isSameAs(reader);
        assertThat(access.getValue().getBook()).isSameAs(book);
    }

    @Test
    void open_refusesDownloadWhenTheBookIsReadOnly_forAMember() {
        withDigital(false);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));

        assertThatThrownBy(() -> service.open(7L, 3L, true, false)).isInstanceOf(DownloadNotAllowedException.class);
        verifyNoInteractions(accessRepository, storage);
    }

    @Test
    void open_allowsDownloadWhenTheBookPermitsIt_andLogsADownload() {
        withDigital(true);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(storage.load(book.getDigitalFileKey())).thenReturn(new ByteArrayResource(new byte[]{1}));
        when(userRepository.getReferenceById(3L)).thenReturn(UserEntity.builder().id(3L).build());

        service.open(7L, 3L, true, false);

        ArgumentCaptor<DigitalAccessEntity> access = ArgumentCaptor.forClass(DigitalAccessEntity.class);
        verify(accessRepository).save(access.capture());
        assertThat(access.getValue().getType()).isEqualTo(DigitalAccessType.DOWNLOAD);
    }

    @Test
    void open_lettingStaffDownloadEvenWhenReadOnly() {
        withDigital(false);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(storage.load(book.getDigitalFileKey())).thenReturn(new ByteArrayResource(new byte[]{1}));
        when(userRepository.getReferenceById(1L)).thenReturn(UserEntity.builder().id(1L).build());

        assertThat(service.open(7L, 1L, true, true)).isNotNull();
    }

    @Test
    void open_hidesADeactivatedBookFromMembersButNotFromStaff() {
        withDigital(false);
        book.setActive(false);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));

        assertThatThrownBy(() -> service.open(7L, 3L, false, false)).isInstanceOf(DigitalNotFoundException.class);

        when(storage.load(book.getDigitalFileKey())).thenReturn(new ByteArrayResource(new byte[]{1}));
        when(userRepository.getReferenceById(1L)).thenReturn(UserEntity.builder().id(1L).build());
        assertThat(service.open(7L, 1L, false, true)).isNotNull();
    }

    @Test
    void open_throwsWhenTheBookHasNoDigitalEdition() {
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));

        assertThatThrownBy(() -> service.open(7L, 3L, false, false)).isInstanceOf(DigitalNotFoundException.class);
    }

    @Test
    void open_throwsWhenTheFileWasLostFromDisk() {
        withDigital(false);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(storage.load(book.getDigitalFileKey())).thenReturn(new FileSystemResource("no-existe-" + System.nanoTime() + ".pdf"));

        assertThatThrownBy(() -> service.open(7L, 3L, false, false)).isInstanceOf(DigitalNotFoundException.class);
        verifyNoInteractions(accessRepository);
    }

    @Test
    void info_countsReadsAndDownloads() {
        withDigital(true);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));
        when(accessRepository.countByBookIdAndType(7L, DigitalAccessType.READ)).thenReturn(12L);
        when(accessRepository.countByBookIdAndType(7L, DigitalAccessType.DOWNLOAD)).thenReturn(3L);

        DigitalInfoResponse info = service.info(7L);

        assertThat(info.reads()).isEqualTo(12);
        assertThat(info.downloads()).isEqualTo(3);
        assertThat(info.fileName()).isEqualTo("algoritmos.pdf");
    }

    @Test
    void info_reportsAbsentWhenThereIsNoDigitalEdition() {
        when(bookRepository.findById(7L)).thenReturn(Optional.of(book));

        assertThat(service.info(7L).present()).isFalse();
    }
}
