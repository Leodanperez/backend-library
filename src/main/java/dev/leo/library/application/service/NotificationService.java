package dev.leo.library.application.service;

import dev.leo.library.application.dto.response.NotificationResponse;
import dev.leo.library.domain.model.NotificationType;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.NotificationEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.NotificationJpaRepository;
import dev.leo.library.shared.dto.PaginatedResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Notificaciones dentro del sistema, con envío opcional por correo (app.mail.enabled=true y spring.mail.* configurado).
 * Un fallo al notificar nunca debe romper la operación de negocio que lo originó.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationJpaRepository repository;
    private final ObjectProvider<JavaMailSender> mailSender;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:no-reply@library.local}")
    private String mailFrom;

    @Transactional(readOnly = true)
    public PaginatedResponse<NotificationResponse> findMine(Long userId, boolean unreadOnly, int page, int perPage) {
        PageRequest pageable = PageRequest.of(page - 1, perPage, Sort.by("createdAt").descending());
        Page<NotificationEntity> result = unreadOnly
                ? repository.findByUserIdAndReadAtIsNull(userId, pageable)
                : repository.findByUserId(userId, pageable);
        return PaginatedResponse.of(result.getContent().stream().map(NotificationResponse::from).toList(),
                page, perPage, result.getTotalElements());
    }

    public long countUnread(Long userId) {
        return repository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public void markAsRead(Long id, Long userId) {
        NotificationEntity n = repository.findById(id)
                .filter(x -> x.getUser().getId().equals(userId))
                .orElseThrow(() -> new IllegalArgumentException("Notificación no encontrada"));
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now());
            repository.save(n);
        }
    }

    @Transactional
    public int markAllAsRead(Long userId) {
        return repository.markAllAsRead(userId, Instant.now());
    }

    /** Crea la notificación y, si está habilitado, envía el correo. Nunca lanza excepciones. */
    public void notify(UserEntity user, NotificationType type, String title, String message) {
        if (user == null) return;
        try {
            repository.save(NotificationEntity.builder().user(user).type(type).title(title).message(message).build());
        } catch (Exception e) {
            log.warn("No se pudo guardar la notificación para el usuario {}: {}", user.getId(), e.getMessage());
            return;
        }
        sendEmail(user, title, message);
    }

    private void sendEmail(UserEntity user, String title, String message) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (!mailEnabled || sender == null || user.getEmail() == null) return;
        try {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(mailFrom);
            mail.setTo(user.getEmail());
            mail.setSubject(title);
            mail.setText(message);
            sender.send(mail);
        } catch (Exception e) {
            log.warn("No se pudo enviar el correo a {}: {}", user.getEmail(), e.getMessage());
        }
    }
}