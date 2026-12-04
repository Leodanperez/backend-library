package dev.leo.library.domain.model;

public enum ReservationStatus {
    /** En cola esperando que se libere un ejemplar. */
    WAITING,
    /** Hay un ejemplar apartado; el usuario debe pedirlo antes de que venza. */
    READY,
    FULFILLED,
    CANCELLED,
    EXPIRED
}