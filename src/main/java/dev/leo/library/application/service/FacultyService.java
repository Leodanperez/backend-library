package dev.leo.library.application.service;

import dev.leo.library.application.dto.request.FacultyRequest;
import dev.leo.library.application.dto.response.FacultyResponse;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.domain.exception.FacultyNotFoundException;
import dev.leo.library.domain.port.input.FacultyUseCase;
import dev.leo.library.infrastructure.adapter.output.persistence.adapter.AcademicSpec;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.FacultyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.CareerJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.FacultyJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FacultyService implements FacultyUseCase {

    private final FacultyJpaRepository repository;
    private final CareerJpaRepository careerRepository;

    @Override
    public PaginatedResponse<FacultyResponse> findAll(String q, Boolean active, int page, int perPage) {
        Page<FacultyEntity> result = repository.findAll(AcademicSpec.faculties(q, active),
                PageRequest.of(page - 1, perPage, Sort.by("name").ascending()));
        return PaginatedResponse.of(result.getContent().stream().map(FacultyResponse::from).toList(),
                page, perPage, result.getTotalElements());
    }

    @Override
    public List<SelectItem> findAllForSelect() {
        return repository.findAll(AcademicSpec.faculties(null, true), Sort.by("name").ascending()).stream()
                .map(f -> new SelectItem(f.getId(), f.getName())).toList();
    }

    public FacultyEntity findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new FacultyNotFoundException(id));
    }

    @Override
    public FacultyResponse findById(Long id) {
        return FacultyResponse.from(findEntityById(id));
    }

    @Override
    @Transactional
    public FacultyResponse save(FacultyRequest dto) {
        if (repository.existsByCode(dto.code()))
            throw new IllegalStateException("Ya existe una facultad con el código: " + dto.code());
        if (repository.existsByName(dto.name()))
            throw new IllegalStateException("Ya existe una facultad con el nombre: " + dto.name());
        return FacultyResponse.from(repository.save(
                FacultyEntity.builder().code(dto.code()).name(dto.name()).active(true).build()));
    }

    @Override
    @Transactional
    public void update(Long id, FacultyRequest dto) {
        FacultyEntity faculty = findEntityById(id);
        if (!dto.code().equals(faculty.getCode()) && repository.existsByCode(dto.code()))
            throw new IllegalStateException("Ya existe una facultad con el código: " + dto.code());
        if (!dto.name().equals(faculty.getName()) && repository.existsByName(dto.name()))
            throw new IllegalStateException("Ya existe una facultad con el nombre: " + dto.name());
        faculty.setCode(dto.code());
        faculty.setName(dto.name());
        repository.save(faculty);
    }

    @Override
    @Transactional
    public void activate(Long id) {
        FacultyEntity faculty = findEntityById(id);
        faculty.setActive(true);
        repository.save(faculty);
    }

    @Override
    @Transactional
    public void deactivate(Long id) {
        FacultyEntity faculty = findEntityById(id);
        faculty.setActive(false);
        repository.save(faculty);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        FacultyEntity faculty = findEntityById(id);
        if (careerRepository.existsByFacultyId(id))
            throw new IllegalStateException("No se puede eliminar una facultad que tiene carreras asociadas");
        repository.delete(faculty);
    }
}