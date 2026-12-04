package dev.leo.library.domain.port.input;

import dev.leo.library.application.dto.request.FacultyRequest;
import dev.leo.library.application.dto.response.FacultyResponse;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.shared.dto.PaginatedResponse;

import java.util.List;

public interface FacultyUseCase {
    PaginatedResponse<FacultyResponse> findAll(String q, Boolean active, int page, int perPage);
    List<SelectItem> findAllForSelect();
    FacultyResponse findById(Long id);
    FacultyResponse save(FacultyRequest dto);
    void update(Long id, FacultyRequest dto);
    void activate(Long id);
    void deactivate(Long id);
    void delete(Long id);
}