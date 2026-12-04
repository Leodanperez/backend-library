package dev.leo.library.infrastructure.security;

import dev.leo.library.application.service.AuditLogService;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.AuditLogEntity;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Registra en audit_logs toda operación que modifica datos (POST, PUT, PATCH, DELETE) sobre /api/v1.
 * No guarda cuerpos de petición para no persistir contraseñas ni datos personales.
 * Corre dentro de la cadena de Spring Security, por lo que el usuario autenticado ya está disponible.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuditFilter extends OncePerRequestFilter {

    private static final Set<String> AUDITED_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final AuditLogService auditLogService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !AUDITED_METHODS.contains(request.getMethod()) || !request.getRequestURI().startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } finally {
            record(request, response);
        }
    }

    private void record(HttpServletRequest request, HttpServletResponse response) {
        try {
            String[] segments = request.getRequestURI().substring("/api/v1/".length()).split("/");
            String entityType = segments.length > 0 && !segments[0].isBlank() ? segments[0] : null;
            Long entityId = null;
            String action = null;
            for (int i = 1; i < segments.length; i++) {
                if (entityId == null && segments[i].matches("\\d{1,18}")) entityId = Long.parseLong(segments[i]);
                else if (action == null) action = segments[i];
            }
            if (action == null && entityId == null && segments.length > 1) action = segments[1];

            AuditLogEntity.AuditLogEntityBuilder entry = AuditLogEntity.builder()
                    .httpMethod(request.getMethod())
                    .path(truncate(request.getRequestURI(), 300))
                    .entityType(truncate(entityType, 50))
                    .entityId(entityId)
                    .action(truncate(action, 50))
                    .status(response.getStatus())
                    .ipAddress(truncate(clientIp(request), 64));

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
                entry.actorId(principal.user().getId())
                        .actorEmail(principal.user().getEmail())
                        .actorRole(principal.user().getRole().name());
            }
            auditLogService.record(entry.build());
        } catch (Exception e) {
            log.warn("No se pudo registrar la auditoría: {}", e.getMessage());
        }
    }

    private static String clientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}