package dev.leo.library.infrastructure.adapter.input.scheduler;

import dev.leo.library.application.service.ReservationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ReservationScheduler {

    private final ReservationService reservationService;

    // Cada 15 minutos: vence reservas READY no retiradas y pasa el ejemplar al siguiente en la cola
    @Scheduled(cron = "0 */15 * * * *")
    public void expireReadyReservations() {
        reservationService.expireReadyReservations();
    }
}