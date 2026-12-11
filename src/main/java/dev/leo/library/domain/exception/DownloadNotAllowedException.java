package dev.leo.library.domain.exception;

public class DownloadNotAllowedException extends RuntimeException {
    public DownloadNotAllowedException() {
        super("Este libro digital solo se puede leer en línea; la descarga no está permitida");
    }
}
