package dev.leo.library.domain.port.input;

import dev.leo.library.application.dto.request.CareerRequest;
import dev.leo.library.application.dto.response.CareerResponse;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.shared.dto.PaginatedResponse;

import java.util.List;

public interface CareerUseCase {
    PaginatedResponse<CareerResponse> findAll(String q, Long facultyId, Boolean active, int page, int perPage);
    List<SelectItem> findAllForSelect(Long facultyId);
    CareerResponse findById(Long id);
    CareerResponse save(CareerRequest dto);
    void update(Long id, CareerRequest dto);
    void activate(Long id);
    void deactivate(Long id);
    void delete(Long id);
}