package dev.leo.library.application.dto.response;

import dev.leo.library.domain.model.CopyCondition;
import dev.leo.library.domain.model.CopyStatus;

import java.util.List;
import java.util.Set;

public record BookDetailResponse(
        Long id,
        String title,
        String isbn,
        String description,
        Integer publicationYear,
        Integer pages,
        String language,
        String publisher,
        String coverUrl,
        String authorFullName,
        String category,
        int availableCopies,
        boolean available,
        /** El libro tiene edición digital y el usuario puede leerla en línea. */
        boolean digital,
        /** Además de leerla, se permite descargar el PDF. */
        boolean allowDownload,
        /** El usuario que consulta ya tiene este libro solicitado o en préstamo. */
        boolean requestedByMe,
        /** Estado de la reserva activa del usuario sobre este libro (WAITING o READY), o null. */
        String myReservationStatus,
        List<CopyInfo> copies
) {
    public record CopyInfo(Long id, String code, CopyStatus status, CopyCondition condition, String location, boolean requested, boolean reservedForMe) {
        /** `requested`: el ejemplar está disponible pero otro usuario ya lo solicitó y espera aprobación. */
        /** `reservedForMe`: el ejemplar está apartado (RESERVED) para el usuario que consulta y puede pedirlo. */
        public static CopyInfo from(BookCopyResponse copy, boolean requested, boolean reservedForMe) {
            return new CopyInfo(copy.id(), copy.code(), copy.status(), copy.condition(), copy.location(), requested, reservedForMe);
        }
    }

    public static BookDetailResponse from(BookResponse book, List<BookCopyResponse> copies, Set<Long> requestedCopyIds,
                                          boolean requestedByMe, String myReservationStatus, Set<Long> reservedForMeIds) {
        List<CopyInfo> copyInfos = copies.stream()
                .map(c -> CopyInfo.from(c, requestedCopyIds.contains(c.id()), reservedForMeIds.contains(c.id()))).toList();
        long available = copies.stream()
                .filter(c -> c.status() == CopyStatus.AVAILABLE && !requestedCopyIds.contains(c.id()))
                .count();
        return new BookDetailResponse(
                book.id(), book.title(), book.isbn(), book.description(),
                book.publicationYear(), book.pages(), book.language(),
                book.publisher(), book.coverUrl(),
                book.authorName(),
                book.categoryName(),
                (int) available,
                available > 0,
                book.digital(),
                book.allowDownload(),
                requestedByMe,
                myReservationStatus,
                copyInfos
        );
    }
}
