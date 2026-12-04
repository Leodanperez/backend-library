package dev.leo.library.domain.port.input;

import dev.leo.library.application.dto.response.ReservationResponse;
import dev.leo.library.domain.model.ReservationStatus;
import dev.leo.library.shared.dto.PaginatedResponse;

public interface ReservationUseCase {
    PaginatedResponse<ReservationResponse> findAll(Long userId, Long bookId, ReservationStatus status, int page, int perPage);
    ReservationResponse create(Long bookId, Long userId);
    void cancelByUser(Long id, Long userId);
    void cancel(Long id);
}