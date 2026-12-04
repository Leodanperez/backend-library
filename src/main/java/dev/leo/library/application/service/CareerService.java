package dev.leo.library.application.service;

import dev.leo.library.application.dto.request.CareerRequest;
import dev.leo.library.application.dto.response.CareerResponse;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.domain.exception.CareerNotFoundException;
import dev.leo.library.domain.port.input.CareerUseCase;
import dev.leo.library.infrastructure.adapter.output.persistence.adapter.AcademicSpec;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.CareerEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.CareerJpaRepository;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.UserJpaRepository;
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
public class CareerService implements CareerUseCase {

    private final CareerJpaRepository repository;
    private final FacultyService facultyService;
    private final UserJpaRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<CareerResponse> findAll(String q, Long facultyId, Boolean active, int page, int perPage) {
        Page<CareerEntity> result = repository.findAll(AcademicSpec.careers(q, facultyId, active),
                PageRequest.of(page - 1, perPage, Sort.by("name").ascending()));
        return PaginatedResponse.of(result.getContent().stream().map(CareerResponse::from).toList(),
                page, perPage, result.getTotalElements());
    }

    @Override
    public List<SelectItem> findAllForSelect(Long facultyId) {
        return repository.findAll(AcademicSpec.careers(null, facultyId, true), Sort.by("name").ascending()).stream()
                .map(c -> new SelectItem(c.getId(), c.getName())).toList();
    }

    public CareerEntity findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new CareerNotFoundException(id));
    }

    @Override
    @Transactional(readOnly = true)
    public CareerResponse findById(Long id) {
        return CareerResponse.from(findEntityById(id));
    }

    @Override
    @Transactional
    public CareerResponse save(CareerRequest dto) {
        if (repository.existsByCode(dto.code()))
            throw new IllegalStateException("Ya existe una carrera con el código: " + dto.code());
        return CareerResponse.from(repository.save(CareerEntity.builder()
                .code(dto.code()).name(dto.name()).faculty(facultyService.findEntityById(dto.facultyId()))
                .durationSemesters(dto.durationSemesters()).active(true).build()));
    }

    @Override
    @Transactional
    public void update(Long id, CareerRequest dto) {
        CareerEntity career = findEntityById(id);
        if (!dto.code().equals(career.getCode()) && repository.existsByCode(dto.code()))
            throw new IllegalStateException("Ya existe una carrera con el código: " + dto.code());
        career.setCode(dto.code());
        career.setName(dto.name());
        career.setFaculty(facultyService.findEntityById(dto.facultyId()));
        career.setDurationSemesters(dto.durationSemesters());
        repository.save(career);
    }

    @Override
    @Transactional
    public void activate(Long id) {
        CareerEntity career = findEntityById(id);
        career.setActive(true);
        repository.save(career);
    }

    @Override
    @Transactional
    public void deactivate(Long id) {
        CareerEntity career = findEntityById(id);
        career.setActive(false);
        repository.save(career);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        CareerEntity career = findEntityById(id);
        if (userRepository.existsByCareerId(id))
            throw new IllegalStateException("No se puede eliminar una carrera que tiene usuarios asociados");
        repository.delete(career);
    }
}