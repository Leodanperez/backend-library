package dev.leo.library.application.dto.response;

/** Evento en tiempo real: la notificación nueva y cuántas le quedan sin leer al usuario. */
public record NotificationEvent(NotificationResponse notification, long unread) {}