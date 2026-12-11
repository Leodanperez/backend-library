package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.response.DigitalFile;
import dev.leo.library.application.dto.response.DigitalInfoResponse;
import dev.leo.library.application.service.BookDigitalService;
import dev.leo.library.domain.exception.DigitalNotFoundException;
import dev.leo.library.domain.exception.DownloadNotAllowedException;
import dev.leo.library.domain.model.UserRole;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.security.UserPrincipal;
import dev.leo.library.shared.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BookDigitalControllerTest {

    private static final byte[] PDF = "%PDF-1.7 contenido".getBytes(StandardCharsets.US_ASCII);

    private BookDigitalService service;

    private static HandlerMethodArgumentResolver principal(long id, UserRole role) {
        UserPrincipal principal = new UserPrincipal(UserEntity.builder().id(id).email("u@u.edu").role(role).build());
        return new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(AuthenticationPrincipal.class);
            }

            @Override
            public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav, NativeWebRequest request,
                                          WebDataBinderFactory binderFactory) {
                return principal;
            }
        };
    }

    private MockMvc mvc(UserRole role) {
        return MockMvcBuilders.standaloneSetup(new BookDigitalController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(principal(3L, role))
                .build();
    }

    @BeforeEach
    void setUp() {
        service = mock(BookDigitalService.class);
    }

    @Test
    void reading_servesThePdfInlineWithoutCachingItAndWithoutSniffing() throws Exception {
        when(service.open(7L, 3L, false, false)).thenReturn(new DigitalFile(new ByteArrayResource(PDF), "Álgebra lineal.pdf", PDF.length));

        mvc(UserRole.STUDENT).perform(get("/api/v1/books/7/digital/file"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("filename")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(content().bytes(PDF));
    }

    @Test
    void download_isServedAsAttachment() throws Exception {
        when(service.open(7L, 3L, true, false)).thenReturn(new DigitalFile(new ByteArrayResource(PDF), "libro.pdf", PDF.length));

        mvc(UserRole.STUDENT).perform(get("/api/v1/books/7/digital/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));
    }

    @Test
    void download_isForbiddenWhenTheBookIsReadOnly() throws Exception {
        when(service.open(7L, 3L, true, false)).thenThrow(new DownloadNotAllowedException());

        mvc(UserRole.STUDENT).perform(get("/api/v1/books/7/digital/download"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("solo se puede leer en línea")));
    }

    @Test
    void staffIsRecognisedWhenOpening() throws Exception {
        when(service.open(7L, 3L, false, true)).thenReturn(new DigitalFile(new ByteArrayResource(PDF), "libro.pdf", PDF.length));

        mvc(UserRole.LIBRARIAN).perform(get("/api/v1/books/7/digital/file")).andExpect(status().isOk());
        verify(service).open(7L, 3L, false, true);
    }

    @Test
    void reading_isNotFoundWhenTheBookHasNoDigitalEdition() throws Exception {
        when(service.open(7L, 3L, false, false)).thenThrow(new DigitalNotFoundException(7L));

        mvc(UserRole.STUDENT).perform(get("/api/v1/books/7/digital/file")).andExpect(status().isNotFound());
    }

    @Test
    void upload_acceptsAMultipartPdfAndDefaultsToReadOnly() throws Exception {
        when(service.upload(eq(7L), eq("tesis.pdf"), any(InputStream.class), eq(false)))
                .thenReturn(new DigitalInfoResponse(true, "tesis.pdf", (long) PDF.length, false, Instant.parse("2027-01-10T12:00:00Z"), 0, 0));

        mvc(UserRole.LIBRARIAN).perform(multipart("/api/v1/books/7/digital")
                        .file(new MockMultipartFile("file", "tesis.pdf", "application/pdf", PDF)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.present").value(true))
                .andExpect(jsonPath("$.allowDownload").value(false));
    }

    @Test
    void upload_passesTheDownloadFlag() throws Exception {
        when(service.upload(eq(7L), any(), any(InputStream.class), eq(true)))
                .thenReturn(new DigitalInfoResponse(true, "a.pdf", 1L, true, Instant.now(), 0, 0));

        mvc(UserRole.ADMIN).perform(multipart("/api/v1/books/7/digital")
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf", PDF))
                        .param("allowDownload", "true"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.allowDownload").value(true));
    }

    @Test
    void upload_rejectsAnEmptyFileWithoutCallingTheService() throws Exception {
        mvc(UserRole.ADMIN).perform(multipart("/api/v1/books/7/digital")
                        .file(new MockMultipartFile("file", "vacio.pdf", "application/pdf", new byte[0])))
                .andExpect(status().isBadRequest());

        verify(service, never()).upload(anyLong(), any(), any(), anyBoolean());
    }

    @Test
    void upload_relaysAServiceRejectionOfNonPdfContent() throws Exception {
        when(service.upload(anyLong(), any(), any(InputStream.class), anyBoolean()))
                .thenThrow(new IllegalArgumentException("El archivo no es un PDF válido"));

        mvc(UserRole.ADMIN).perform(multipart("/api/v1/books/7/digital")
                        .file(new MockMultipartFile("file", "malware.pdf", "application/pdf", "MZ...".getBytes(StandardCharsets.US_ASCII))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("no es un PDF")));
    }

    @Test
    void settings_updateTheDownloadPermission() throws Exception {
        when(service.updateSettings(7L, true)).thenReturn(new DigitalInfoResponse(true, "a.pdf", 1L, true, Instant.now(), 4, 1));

        mvc(UserRole.LIBRARIAN).perform(patch("/api/v1/books/7/digital/settings")
                        .contentType("application/json").content("{\"allowDownload\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowDownload").value(true))
                .andExpect(jsonPath("$.reads").value(4));
    }

    @Test
    void remove_deletesTheDigitalEdition() throws Exception {
        mvc(UserRole.ADMIN).perform(delete("/api/v1/books/7/digital")).andExpect(status().isOk());

        verify(service).remove(7L);
    }

    @Test
    void anOversizedUploadIsAnsweredWith413AndAClearMessage() {
        var response = new GlobalExceptionHandler().handleUploadTooLarge(new MaxUploadSizeExceededException(50L * 1024 * 1024));

        assertThat(response.get("error")).contains("tamaño máximo");
    }
}
