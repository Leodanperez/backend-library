package dev.leo.library.application.service;

import dev.leo.library.application.dto.request.UserRequest;
import dev.leo.library.application.dto.request.UserUpdateRequest;
import dev.leo.library.application.dto.response.SelectOptionsResponse.SelectItem;
import dev.leo.library.application.dto.response.UserResponse;
import dev.leo.library.domain.exception.CareerNotFoundException;
import dev.leo.library.domain.exception.UserNotFoundException;
import dev.leo.library.domain.model.AcademicStatus;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.CareerEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.CareerJpaRepository;
import dev.leo.library.domain.model.UserRole;
import dev.leo.library.domain.port.input.UserUseCase;
import dev.leo.library.infrastructure.adapter.output.persistence.adapter.UserSpec;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.UserJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService implements UserUseCase {

    private final UserJpaRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final CareerJpaRepository careerRepository;

    private CareerEntity resolveCareer(Long careerId) {
        if (careerId == null) return null;
        return careerRepository.findById(careerId).orElseThrow(() -> new CareerNotFoundException(careerId));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @Override
    public List<SelectItem> findAllForSelect() {
        return repository.findAll(Sort.by("lastName").ascending()).stream()
                .filter(UserEntity::isActive)
                .map(u -> new SelectItem(u.getId(), u.getFirstName() + " " + u.getLastName()))
                .toList();
    }

    @Override
    public PaginatedResponse<UserResponse> findAll(String q, UserRole role, Boolean active, int page, int perPage) {
        Page<UserEntity> result = repository.findAll(
                UserSpec.filter(q, role, active),
                PageRequest.of(page - 1, perPage, Sort.by("lastName").ascending())
        );
        return PaginatedResponse.of(result.getContent().stream().map(UserResponse::from).toList(), page, perPage, result.getTotalElements());
    }

    @Override
    public UserEntity findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    @Override
    public UserResponse findById(Long id) {
        return UserResponse.from(findEntityById(id));
    }

    @Override
    public UserEntity findByEmail(String email) {
        return repository.findByEmail(email).orElseThrow(() -> new UserNotFoundException(email));
    }

    @Override
    @Transactional
    public UserResponse save(UserRequest dto) {
        if (repository.existsByEmail(dto.email()))
            throw new IllegalStateException("El correo electrónico ya está registrado: " + dto.email());
        String documentNumber = blankToNull(dto.documentNumber());
        String institutionalCode = blankToNull(dto.institutionalCode());
        if (documentNumber != null && repository.existsByDocumentNumber(documentNumber))
            throw new IllegalStateException("El documento ya está registrado: " + documentNumber);
        if (institutionalCode != null && repository.existsByInstitutionalCode(institutionalCode))
            throw new IllegalStateException("El código institucional ya está registrado: " + institutionalCode);
        return UserResponse.from(repository.save(UserEntity.builder()
                .documentNumber(documentNumber).institutionalCode(institutionalCode)
                .career(resolveCareer(dto.careerId())).semester(dto.semester())
                .academicStatus(dto.academicStatus() != null ? dto.academicStatus() : AcademicStatus.ACTIVE)
                .firstName(dto.firstName()).lastName(dto.lastName()).email(dto.email())
                .password(passwordEncoder.encode(dto.password()))
                .phone(dto.phone()).address(dto.address()).birthDate(dto.birthDate())
                .role(dto.role() != null ? dto.role() : UserRole.STUDENT)
                .mustChangePassword(true).active(true).build()));
    }

    @Override
    @Transactional
    public void update(Long id, UserUpdateRequest dto) {
        UserEntity user = findEntityById(id);
        if (!dto.email().equals(user.getEmail()) && repository.existsByEmail(dto.email()))
            throw new IllegalStateException("El correo electrónico ya está registrado: " + dto.email());
        String documentNumber = blankToNull(dto.documentNumber());
        String institutionalCode = blankToNull(dto.institutionalCode());
        if (documentNumber != null && !documentNumber.equals(user.getDocumentNumber()) && repository.existsByDocumentNumber(documentNumber))
            throw new IllegalStateException("El documento ya está registrado: " + documentNumber);
        if (institutionalCode != null && !institutionalCode.equals(user.getInstitutionalCode()) && repository.existsByInstitutionalCode(institutionalCode))
            throw new IllegalStateException("El código institucional ya está registrado: " + institutionalCode);
        user.setDocumentNumber(documentNumber);
        user.setInstitutionalCode(institutionalCode);
        user.setCareer(resolveCareer(dto.careerId()));
        user.setSemester(dto.semester());
        if (dto.academicStatus() != null) user.setAcademicStatus(dto.academicStatus());
        user.setFirstName(dto.firstName()); user.setLastName(dto.lastName());
        user.setEmail(dto.email()); user.setPhone(dto.phone());
        user.setAddress(dto.address()); user.setBirthDate(dto.birthDate());
        if (dto.role() != null) user.setRole(dto.role());
        if (dto.active() != null) user.setActive(dto.active());
        repository.save(user);
    }

    @Override
    @Transactional
    public void activate(Long id) {
        UserEntity user = findEntityById(id);
        user.setActive(true);
        repository.save(user);
    }

    @Override
    @Transactional
    public void deactivate(Long id) {
        UserEntity user = findEntityById(id);
        user.setActive(false);
        repository.save(user);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        repository.delete(findEntityById(id));
    }

    @Override
    @Transactional
    public void changePassword(Long id, String currentPassword, String newPassword) {
        UserEntity user = findEntityById(id);
        if (!passwordEncoder.matches(currentPassword, user.getPassword()))
            throw new IllegalArgumentException("La contraseña actual es incorrecta");
        if (passwordEncoder.matches(newPassword, user.getPassword()))
            throw new IllegalArgumentException("La nueva contraseña debe ser distinta de la actual");
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        repository.save(user);
    }

    @Override
    @Transactional
    public void resetPassword(Long id, String newPassword) {
        UserEntity user = findEntityById(id);
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(true);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        repository.save(user);
    }
}