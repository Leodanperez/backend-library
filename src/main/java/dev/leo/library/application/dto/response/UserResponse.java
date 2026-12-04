package dev.leo.library.application.dto.response;

import dev.leo.library.domain.model.AcademicStatus;
import dev.leo.library.domain.model.UserRole;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.CareerEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;

import java.time.Instant;
import java.time.LocalDate;

public record UserResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String address,
        LocalDate birthDate,
        UserRole role,
        boolean active,
        Instant registrationDate,
        boolean mustChangePassword,
        String documentNumber,
        String institutionalCode,
        Long careerId,
        String careerName,
        Long facultyId,
        String facultyName,
        Integer semester,
        AcademicStatus academicStatus
) {
    public static UserResponse from(UserEntity user) {
        CareerEntity career = user.getCareer();
        return new UserResponse(
                user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), user.getPhone(), user.getAddress(),
                user.getBirthDate(), user.getRole(), user.isActive(),
                user.getRegistrationDate(), user.isMustChangePassword(),
                user.getDocumentNumber(), user.getInstitutionalCode(),
                career != null ? career.getId() : null,
                career != null ? career.getName() : null,
                career != null ? career.getFaculty().getId() : null,
                career != null ? career.getFaculty().getName() : null,
                user.getSemester(), user.getAcademicStatus()
        );
    }
}