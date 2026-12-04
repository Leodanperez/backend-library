package dev.leo.library.domain.port.input;

import dev.leo.library.application.dto.request.FinePayRequest;
import dev.leo.library.application.dto.request.FineRequest;
import dev.leo.library.application.dto.request.FineWaiveRequest;
import dev.leo.library.application.dto.response.FineResponse;
import dev.leo.library.domain.model.FineStatus;
import dev.leo.library.domain.model.FineType;
import dev.leo.library.shared.dto.PaginatedResponse;

import java.math.BigDecimal;

public interface FineUseCase {
    PaginatedResponse<FineResponse> findAll(Long userId, FineStatus status, FineType type, int page, int perPage);
    PaginatedResponse<FineResponse> findMine(Long userId, FineStatus status, int page, int perPage);
    BigDecimal pendingDebt(Long userId);
    FineResponse findById(Long id);
    FineResponse create(FineRequest dto, Long registeredById);
    void pay(Long id, FinePayRequest dto, Long registeredById);
    void waive(Long id, FineWaiveRequest dto, Long registeredById);
}