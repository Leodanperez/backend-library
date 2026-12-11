package dev.leo.library.infrastructure.adapter.input.rest;

import dev.leo.library.application.dto.response.NotificationResponse;
import dev.leo.library.application.service.NotificationService;
import dev.leo.library.infrastructure.adapter.output.sse.NotificationStream;
import dev.leo.library.infrastructure.security.UserPrincipal;
import dev.leo.library.shared.dto.PaginatedResponse;
import dev.leo.library.shared.dto.SuccessResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "Notifications", description = "Notificaciones del usuario autenticado")
public class NotificationController {

    private final NotificationService service;
    private final NotificationStream stream;

    @Operation(summary = "Recibir mis notificaciones en tiempo real (SSE)")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@AuthenticationPrincipal UserPrincipal principal) {
        return stream.subscribe(principal.user().getId());
    }

    @Operation(summary = "Listar mis notificaciones")
    @GetMapping("/my")
    public PaginatedResponse<NotificationResponse> findMine(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int perPage,
            @AuthenticationPrincipal UserPrincipal principal) {
        return service.findMine(principal.user().getId(), unreadOnly, page, perPage);
    }

    @Operation(summary = "Contar mis notificaciones sin leer")
    @GetMapping("/my/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal UserPrincipal principal) {
        return Map.of("unread", service.countUnread(principal.user().getId()));
    }

    @Operation(summary = "Marcar una notificación como leída")
    @PatchMapping("/{id}/read")
    public ResponseEntity<SuccessResponse> markAsRead(@PathVariable Long id,
                                                      @AuthenticationPrincipal UserPrincipal principal) {
        service.markAsRead(id, principal.user().getId());
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Notificación marcada como leída"));
    }

    @Operation(summary = "Marcar todas mis notificaciones como leídas")
    @PatchMapping("/my/read-all")
    public ResponseEntity<SuccessResponse> markAllAsRead(@AuthenticationPrincipal UserPrincipal principal) {
        service.markAllAsRead(principal.user().getId());
        return ResponseEntity.ok(SuccessResponse.of(HttpStatus.OK.value(), "Notificaciones marcadas como leídas"));
    }
}