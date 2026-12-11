package dev.leo.library.application.dto.response;

import org.springframework.core.io.Resource;

/** Archivo digital listo para enviarse al lector. */
public record DigitalFile(Resource resource, String fileName, long sizeBytes) {}
