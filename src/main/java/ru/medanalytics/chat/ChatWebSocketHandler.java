package ru.medanalytics.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
@Log4j2
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final int MAX_FRAME_BYTES = 16 * 1024;
    private static final int MAX_TEXT_LENGTH = 2000;
    private static final int AUTH_TIMEOUT_SECONDS = 10;

    private final ObjectMapper mapper;
    private final JwtDecoder decoder;
    private final Clock clock;

    private final Map<String, Connection> connections = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        session.setTextMessageSizeLimit(MAX_FRAME_BYTES);

        // Несколько отправителей могут одновременно писать в один сокет.
        var safeSession = new ConcurrentWebSocketSessionDecorator(
                session, 5_000, 64 * 1024
        );
        connections.put(session.getId(), new Connection(
                safeSession, clock.instant().plusSeconds(AUTH_TIMEOUT_SECONDS)
        ));
        log.debug("Chat WebSocket connected");
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage frame) {
        Connection connection = connections.get(session.getId());
        if (connection == null) {
            return;
        }

        try {
            Command command;
            try {
                command = mapper.readValue(frame.getPayload(), Command.class);
            } catch (JsonProcessingException ex) {
                invalidFrame(connection);
                return;
            }

            if (command == null || command.type() == null) {
                invalidFrame(connection);
                return;
            }

            if (connection.identity == null) {
                authenticate(connection, command);
                return;
            }

            Identity sender = validIdentity(connection);
            if (sender == null) {
                return;
            }

            switch (command.type()) {
                case "GROUP_SEND" -> {
                    if (command.recipientId() != null) {
                        error(connection, "BAD_REQUEST",
                                "В общем чате не указывается получатель");
                        return;
                    }
                    publish(connection, sender, null, command.text());
                }
                case "PRIVATE_SEND" -> {
                    Long recipientId = command.recipientId();
                    if (recipientId == null || recipientId <= 0
                            || recipientId == sender.userId()) {
                        error(connection, "BAD_REQUEST",
                                "Выбери другого пользователя");
                        return;
                    }
                    publish(connection, sender, recipientId, command.text());
                }
                default -> error(connection, "BAD_REQUEST", "Неизвестный тип сообщения");
            }
        } catch (RuntimeException ex) {
            // Не логируем JWT, содержимое сообщений или тело входного кадра.
            log.error("Chat processing failed: {}", ex.getClass().getSimpleName());
            close(connection, CloseStatus.SERVER_ERROR);
        }
    }

    private void authenticate(Connection connection, Command command) {
        if (!clock.instant().isBefore(connection.authDeadline)
                || !"AUTH".equals(command.type())
                || command.token() == null
                || command.token().isBlank()) {
            rejectAuthentication(connection);
            return;
        }

        try {
            var jwt = decoder.decode(command.token());
            long userId = Long.parseLong(jwt.getSubject());
            Instant expiresAt = jwt.getExpiresAt();

            if (userId <= 0 || expiresAt == null
                    || !clock.instant().isBefore(expiresAt)) {
                rejectAuthentication(connection);
                return;
            }

            // Подтверждение должно уйти до того, как сокет начнёт получать чат.
            if (send(connection, Map.of("type", "AUTH_OK", "userId", userId))) {
                connection.identity = new Identity(userId, command.token(), expiresAt);
            }
        } catch (JwtException | IllegalArgumentException ex) {
            rejectAuthentication(connection);
        }
    }

    private Identity validIdentity(Connection connection) {
        Identity identity = connection.identity;
        if (identity == null || !connection.session.isOpen()) {
            return null;
        }

        if (!clock.instant().isBefore(identity.expiresAt())) {
            rejectAuthentication(connection);
            return null;
        }

        try {
            decoder.decode(identity.token());
            return identity;
        } catch (JwtException ex) {
            rejectAuthentication(connection);
            return null;
        }
    }

    private void publish(
            Connection source, Identity sender, Long recipientId, String rawText
    ) {
        if (rawText == null || rawText.isBlank()
                || rawText.length() > MAX_TEXT_LENGTH) {
            error(source, "BAD_REQUEST",
                    "Сообщение должно содержать от 1 до 2000 символов");
            return;
        }

        boolean group = recipientId == null;
        var event = new ChatMessage(
                group ? "GROUP_MESSAGE" : "PRIVATE_MESSAGE",
                UUID.randomUUID().toString(),
                sender.userId(),
                recipientId,
                rawText.strip(),
                clock.instant().toString()
        );

        if (group) {
            for (Connection target : connections.values()) {
                if (target == source || validIdentity(target) != null) {
                    send(target, event);
                }
            }
            return;
        }

        // Сначала отправляем получателю. Если у него нет рабочего сокета,
        // не показываем отправителю сообщение как успешно отправленное.
        boolean delivered = false;
        for (Connection target : connections.values()) {
            Identity identity = target.identity;
            if (identity != null && identity.userId() == recipientId
                    && validIdentity(target) != null && send(target, event)) {
                delivered = true;
            }
        }

        if (!delivered) {
            error(source, "RECIPIENT_UNAVAILABLE", "Получатель сейчас недоступен");
            return;
        }

        send(source, event);
        for (Connection target : connections.values()) {
            Identity identity = target.identity;
            if (target != source && identity != null
                    && identity.userId() == sender.userId()
                    && validIdentity(target) != null) {
                send(target, event);
            }
        }
    }

    private void invalidFrame(Connection connection) {
        if (connection.identity == null) {
            rejectAuthentication(connection);
        } else {
            error(connection, "BAD_REQUEST", "Некорректный JSON или тип сообщения");
        }
    }

    private void rejectAuthentication(Connection connection) {
        error(connection, "UNAUTHORIZED", "Войди заново и подключи чат");
        close(connection, CloseStatus.POLICY_VIOLATION);
    }

    private void error(Connection connection, String code, String message) {
        send(connection, Map.of("type", "ERROR", "code", code, "message", message));
    }

    private boolean send(Connection connection, Object event) {
        if (!connection.session.isOpen()) {
            return false;
        }

        try {
            connection.session.sendMessage(
                    new TextMessage(mapper.writeValueAsString(event))
            );
            return true;
        } catch (IOException | IllegalStateException ex) {
            log.debug("Chat socket write failed: {}", ex.getClass().getSimpleName());
            close(connection, CloseStatus.SERVER_ERROR);
            return false;
        }
    }

    @Scheduled(fixedDelay = 2000)
    public void closeExpiredConnections() {
        Instant now = clock.instant();
        for (Connection connection : connections.values()) {
            Identity identity = connection.identity;
            Instant deadline = identity == null
                    ? connection.authDeadline : identity.expiresAt();

            if (!now.isBefore(deadline)) {
                close(connection, CloseStatus.POLICY_VIOLATION);
            }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        connections.remove(session.getId());
        log.debug("Chat WebSocket disconnected: code={}", status.getCode());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        Connection connection = connections.get(session.getId());
        if (connection != null) {
            close(connection, CloseStatus.SERVER_ERROR);
        }
    }

    private void close(Connection connection, CloseStatus status) {
        if (!connections.remove(connection.session.getId(), connection)) {
            return;
        }

        try {
            connection.session.close(status);
        } catch (IOException ex) {
            log.debug("Could not close chat socket: code={}", status.getCode());
        }
    }

    private static final class Connection {
        private final WebSocketSession session;
        private final Instant authDeadline;
        private volatile Identity identity;

        private Connection(WebSocketSession session, Instant authDeadline) {
            this.session = session;
            this.authDeadline = authDeadline;
        }
    }

    private record Identity(long userId, String token, Instant expiresAt) {}

    public record Command(String type, String token, Long recipientId, String text) {}

    public record ChatMessage(
            String type,
            String id,
            long senderId,
            Long recipientId,
            String text,
            String sentAt
    ) {}
}