package dev.leo.library.application.dto.response;

import dev.leo.library.infrastructure.adapter.output.persistence.entity.CareerEntity;

public record CareerResponse(Long id, String code, String name, Long facultyId, String facultyName,
                             Integer durationSemesters, boolean active) {
    public static CareerResponse from(CareerEntity c) {
        return new CareerResponse(c.getId(), c.getCode(), c.getName(), c.getFaculty().getId(),
                c.getFaculty().getName(), c.getDurationSemesters(), c.isActive());
    }
}