package dev.leo.library.domain.port.output;

import org.springframework.core.io.Resource;

import java.io.InputStream;

/** Almacenamiento de las ediciones digitales (PDF). Hoy es una carpeta del servidor; se puede cambiar por S3 sin tocar el resto. */
public interface DigitalFileStoragePort {

    /** Resultado de guardar un archivo: la clave interna con la que se recupera y su tamaño real. */
    record StoredFile(String key, long sizeBytes) {}

    /**
     * Guarda el contenido y devuelve su clave. Lanza {@link IllegalArgumentException} si supera {@code maxBytes};
     * en ese caso no queda ningún archivo parcial.
     */
    StoredFile store(InputStream content, long maxBytes);

    /** Devuelve el archivo; el recurso puede no existir si se perdió del disco. */
    Resource load(String key);

    /** Borra el archivo. Si no existe no hace nada. */
    void delete(String key);
}
