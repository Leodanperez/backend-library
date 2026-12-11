package dev.leo.library.application.service;

import dev.leo.library.application.dto.response.NotificationEvent;
import dev.leo.library.domain.model.NotificationType;
import dev.leo.library.domain.port.output.NotificationPublisherPort;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.NotificationEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.NotificationJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationJpaRepository repository;
    @Mock private ObjectProvider<JavaMailSender> mailSender;
    @Mock private NotificationPublisherPort publisher;
    @InjectMocks private NotificationService service;

    private UserEntity user;

    @BeforeEach
    void setUp() {
        user = UserEntity.builder().id(1L).email("ana@u.edu").firstName("Ana").lastName("Torres").build();
    }

    private NotificationEntity saved() {
        NotificationEntity n = NotificationEntity.builder().id(10L).user(user)
                .type(NotificationType.LOAN_APPROVED).title("Préstamo aprobado").message("Ya puedes retirarlo").build();
        n.setCreatedAt(Instant.parse("2027-01-10T12:00:00Z"));
        return n;
    }

    @Test
    void notify_savesAndPublishesTheEventWithTheUnreadCount() {
        when(repository.save(any(NotificationEntity.class))).thenReturn(saved());
        when(repository.countByUserIdAndReadAtIsNull(1L)).thenReturn(3L);

        service.notify(user, NotificationType.LOAN_APPROVED, "Préstamo aprobado", "Ya puedes retirarlo");

        ArgumentCaptor<NotificationEvent> event = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(publisher).publishNotification(eq(1L), event.capture());
        assertThat(event.getValue().unread()).isEqualTo(3);
        assertThat(event.getValue().notification().title()).isEqualTo("Préstamo aprobado");
        assertThat(event.getValue().notification().read()).isFalse();
    }

    @Test
    void notify_neverFails_whenThePublisherThrows() {
        when(repository.save(any(NotificationEntity.class))).thenReturn(saved());
        when(repository.countByUserIdAndReadAtIsNull(1L)).thenReturn(1L);
        doThrow(new IllegalStateException("conexión rota")).when(publisher).publishNotification(any(), any());

        assertThatCode(() -> service.notify(user, NotificationType.GENERAL, "t", "m")).doesNotThrowAnyException();
    }

    @Test
    void notify_doesNotPublish_whenSavingFails() {
        when(repository.save(any(NotificationEntity.class))).thenThrow(new IllegalStateException("db caída"));

        service.notify(user, NotificationType.GENERAL, "t", "m");

        verifyNoInteractions(publisher);
    }

    @Test
    void notify_ignoresAMissingUser() {
        service.notify(null, NotificationType.GENERAL, "t", "m");

        verifyNoInteractions(repository, publisher);
    }

    @Test
    void notify_publishesOnlyAfterTheTransactionCommits() {
        when(repository.save(any(NotificationEntity.class))).thenReturn(saved());
        when(repository.countByUserIdAndReadAtIsNull(1L)).thenReturn(1L);

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.notify(user, NotificationType.GENERAL, "t", "m");
            verifyNoInteractions(publisher); // todavía dentro de la transacción: nada se anuncia

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            verify(publisher).publishNotification(eq(1L), any(NotificationEvent.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void notify_neverPublishes_whenTheTransactionIsRolledBack() {
        when(repository.save(any(NotificationEntity.class))).thenReturn(saved());

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.notify(user, NotificationType.GENERAL, "t", "m");
            // sin afterCommit: la transacción se revierte
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verifyNoInteractions(publisher);
    }

    @Test
    void markAsRead_publishesTheNewUnreadCount() {
        NotificationEntity unread = saved();
        when(repository.findById(10L)).thenReturn(Optional.of(unread));
        when(repository.countByUserIdAndReadAtIsNull(1L)).thenReturn(2L);

        service.markAsRead(10L, 1L);

        assertThat(unread.getReadAt()).isNotNull();
        verify(publisher).publishUnreadCount(1L, 2L);
    }

    @Test
    void markAsRead_doesNotRepublish_whenAlreadyRead() {
        NotificationEntity read = saved();
        read.setReadAt(Instant.now());
        when(repository.findById(10L)).thenReturn(Optional.of(read));

        service.markAsRead(10L, 1L);

        verifyNoInteractions(publisher);
    }

    @Test
    void markAllAsRead_publishesZeroUnread() {
        when(repository.markAllAsRead(eq(1L), any(Instant.class))).thenReturn(4);
        when(repository.countByUserIdAndReadAtIsNull(1L)).thenReturn(0L);

        int updated = service.markAllAsRead(1L);

        assertThat(updated).isEqualTo(4);
        verify(publisher).publishUnreadCount(1L, 0L);
    }
}
