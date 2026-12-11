package dev.leo.library.domain.port.output;

import dev.leo.library.application.dto.response.NotificationEvent;

/** Entrega en tiempo real a los clientes conectados de un usuario. Es un "mejor esfuerzo": nunca debe romper la operación de negocio. */
public interface NotificationPublisherPort {

    /** Una notificación nueva acaba de crearse. */
    void publishNotification(Long userId, NotificationEvent event);

    /** El contador de no leídas cambió (por ejemplo, se marcaron como leídas desde otra pestaña). */
    void publishUnreadCount(Long userId, long unread);
}