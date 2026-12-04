package dev.leo.library.application.dto.response;

import dev.leo.library.infrastructure.adapter.output.persistence.entity.FacultyEntity;

public record FacultyResponse(Long id, String code, String name, boolean active) {
    public static FacultyResponse from(FacultyEntity f) {
        return new FacultyResponse(f.getId(), f.getCode(), f.getName(), f.isActive());
    }
}