package dev.leo.library.domain.model;

import java.util.List;

public enum UserRole {
    ADMIN,
    LIBRARIAN,
    STUDENT,
    TEACHER,
    STAFF;

    /** Roles que pueden pedir libros prestados. */
    public static List<UserRole> borrowers() {
        return List.of(STUDENT, TEACHER, STAFF);
    }
}