package dev.leo.library.infrastructure.adapter.output.sse;

import dev.leo.library.application.dto.response.NotificationEvent;
import dev.leo.library.application.dto.response.NotificationResponse;
import dev.leo.library.application.service.NotificationService;
import dev.leo.library.domain.model.NotificationType;
import dev.leo.library.domain.model.UserRole;
import dev.leo.library.infrastructure.adapter.input.rest.NotificationController;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.UserEntity;
import dev.leo.library.infrastructure.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationStreamTest {

    private NotificationStream stream;
    private MockMvc mvc;

    /** Simula al usuario autenticado que Spring Security inyectaría con {@code @AuthenticationPrincipal}. */
    private static HandlerMethodArgumentResolver principalOf(long userId) {
        UserPrincipal principal = new UserPrincipal(UserEntity.builder().id(userId).email("u" + userId + "@u.edu").role(UserRole.STUDENT).build());
        return new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(AuthenticationPrincipal.class);
            }

            @Override
            public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav, NativeWebRequest request,
                                          WebDataBinderFactory binderFactory) {
                return principal;
            }
        };
    }

    private MockMvc mvcFor(long userId) {
        return MockMvcBuilders.standaloneSetup(new NotificationController(mock(NotificationService.class), stream))
                .setCustomArgumentResolvers(principalOf(userId))
                .build();
    }

    private static NotificationEvent event(String title, long unread) {
        return new NotificationEvent(
                new NotificationResponse(10L, NotificationType.LOAN_APPROVED, title, "Detalle", false, Instant.parse("2027-01-10T12:00:00Z")),
                unread);
    }

    @BeforeEach
    void setUp() {
        stream = new NotificationStream();
        mvc = mvcFor(1L);
    }

    @Test
    void connectingOpensAnEventStreamAndConfirmsReadiness() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/notifications/stream"))
                .andExpect(request().asyncStarted())
                .andReturn();

        assertThat(result.getResponse().getContentType()).startsWith("text/event-stream");
        assertThat(result.getResponse().getContentAsString()).contains("event:ready");
        assertThat(stream.connectionCount(1L)).isEqualTo(1);
    }

    @Test
    void aNewNotificationReachesTheOpenConnectionOfThatUser() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/notifications/stream")).andExpect(request().asyncStarted()).andReturn();

        stream.publishNotification(1L, event("Préstamo aprobado", 2));

        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).contains("event:notification").contains("Préstamo aprobado").contains("\"unread\":2");
    }

    @Test
    void anotherUserDoesNotReceiveIt() throws Exception {
        MvcResult mine = mvc.perform(get("/api/v1/notifications/stream")).andExpect(request().asyncStarted()).andReturn();
        MvcResult theirs = mvcFor(2L).perform(get("/api/v1/notifications/stream")).andExpect(request().asyncStarted()).andReturn();

        stream.publishNotification(2L, event("Solo para el usuario 2", 1));

        assertThat(theirs.getResponse().getContentAsString()).contains("Solo para el usuario 2");
        assertThat(mine.getResponse().getContentAsString()).doesNotContain("Solo para el usuario 2");
    }

    @Test
    void everyOpenTabOfTheUserReceivesTheUnreadCountUpdate() throws Exception {
        MvcResult tabA = mvc.perform(get("/api/v1/notifications/stream")).andExpect(request().asyncStarted()).andReturn();
        MvcResult tabB = mvc.perform(get("/api/v1/notifications/stream")).andExpect(request().asyncStarted()).andReturn();

        stream.publishUnreadCount(1L, 0);

        assertThat(tabA.getResponse().getContentAsString()).contains("event:unread").contains("\"unread\":0");
        assertThat(tabB.getResponse().getContentAsString()).contains("event:unread").contains("\"unread\":0");
        assertThat(stream.connectionCount(1L)).isEqualTo(2);
    }

    @Test
    void heartbeatKeepsConnectionsAlive() throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/notifications/stream")).andExpect(request().asyncStarted()).andReturn();

        stream.heartbeat();

        assertThat(result.getResponse().getContentAsString()).contains(":ping");
    }

    @Test
    void limitsTheNumberOfSimultaneousConnectionsPerUser() throws Exception {
        for (int i = 0; i < NotificationStream.MAX_CONNECTIONS_PER_USER + 3; i++) {
            mvc.perform(get("/api/v1/notifications/stream")).andExpect(request().asyncStarted());
        }

        assertThat(stream.connectionCount(1L)).isEqualTo(NotificationStream.MAX_CONNECTIONS_PER_USER);
    }

    @Test
    void publishingToAUserWithoutConnectionsIsHarmless() {
        assertThatCode(() -> {
            stream.publishNotification(99L, event("Nadie escucha", 1));
            stream.publishUnreadCount(99L, 0);
            stream.heartbeat();
        }).doesNotThrowAnyException();
        assertThat(stream.connectionCount(99L)).isZero();
    }

    @Test
    void theEndpointRespondsWithoutErrorsWhenOpened() throws Exception {
        mvc.perform(get("/api/v1/notifications/stream")).andExpect(status().isOk());
    }
}
