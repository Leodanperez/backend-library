package dev.leo.library.infrastructure.adapter.output.sse;

import dev.leo.library.application.dto.response.NotificationEvent;
import dev.leo.library.domain.port.output.NotificationPublisherPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Conexiones SSE (Server-Sent Events) abiertas por usuario. Spring MVC las atiende con servlets asíncronos,
 * así que una conexión inactiva no retiene un hilo de la petición.
 *
 * El registro vive en la memoria del proceso: con varias instancias del backend haría falta un intermediario
 * (por ejemplo Redis Pub/Sub) para repartir los eventos entre ellas.
 */
@Component
@Slf4j
public class NotificationStream implements NotificationPublisherPort {

    /** Menor que la vida del token de acceso; el cliente reconecta solo (renovando el token si hace falta). */
    private static final long TIMEOUT_MS = Duration.ofMinutes(10).toMillis();

    /** Pestañas simultáneas por usuario; al superarlo se cierra la conexión más antigua. */
    static final int MAX_CONNECTIONS_PER_USER = 5;

    private final Map<Long, Deque<SseEmitter>> emitters = new ConcurrentHashMap<>();

    /** Abre una conexión para el usuario y le confirma que ya está escuchando. */
    public SseEmitter subscribe(Long userId) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        Deque<SseEmitter> connections = emitters.computeIfAbsent(userId, id -> new ConcurrentLinkedDeque<>());
        connections.add(emitter);

        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> remove(userId, emitter));

        while (connections.size() > MAX_CONNECTIONS_PER_USER) {
            SseEmitter oldest = connections.pollFirst();
            if (oldest != null && oldest != emitter) close(oldest);
        }

        if (!send(emitter, SseEmitter.event().name("ready").data("ok"))) remove(userId, emitter);
        return emitter;
    }

    @Override
    public void publishNotification(Long userId, NotificationEvent event) {
        broadcast(userId, SseEmitter.event().name("notification").data(event, MediaType.APPLICATION_JSON));
    }

    @Override
    public void publishUnreadCount(Long userId, long unread) {
        broadcast(userId, SseEmitter.event().name("unread").data(new UnreadCount(unread), MediaType.APPLICATION_JSON));
    }

    /** Un comentario periódico mantiene viva la conexión frente a proxies y descubre las que se cayeron. */
    @Scheduled(fixedRate = 25_000)
    void heartbeat() {
        emitters.forEach((userId, connections) -> {
            for (SseEmitter emitter : connections) {
                if (!send(emitter, SseEmitter.event().comment("ping"))) remove(userId, emitter);
            }
        });
    }

    int connectionCount(Long userId) {
        Deque<SseEmitter> connections = emitters.get(userId);
        return connections == null ? 0 : connections.size();
    }

    private void broadcast(Long userId, SseEmitter.SseEventBuilder event) {
        Deque<SseEmitter> connections = emitters.get(userId);
        if (connections == null) return;
        for (SseEmitter emitter : connections) {
            if (!send(emitter, event)) remove(userId, emitter);
        }
    }

    /** `SseEmitter` no admite envíos concurrentes: se serializa por conexión. */
    private boolean send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            synchronized (emitter) {
                emitter.send(event);
            }
            return true;
        } catch (IOException | IllegalStateException e) {
            log.debug("Conexión SSE descartada: {}", e.getMessage());
            return false;
        }
    }

    private void remove(Long userId, SseEmitter emitter) {
        emitters.computeIfPresent(userId, (id, connections) -> {
            connections.remove(emitter);
            return connections.isEmpty() ? null : connections;
        });
        close(emitter);
    }

    private void close(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (IllegalStateException ignored) {
            // ya estaba cerrada
        }
    }

    private record UnreadCount(long unread) {}
}