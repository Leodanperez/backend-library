package dev.leo.library.application.dto.response;

import java.time.Instant;

/** Estado de la edición digital de un libro (para el personal de biblioteca). */
public record DigitalInfoResponse(
        boolean present,
        String fileName,
        Long sizeBytes,
        boolean allowDownload,
        Instant uploadedAt,
        long reads,
        long downloads
) {}
