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
import java.util.concurrent.atomic.AtomicReference;

@Component
@RequiredArgsConstructor
@Log4j2
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final int MAX_FRAME_BYTES = 16 * 1024;
    private static final int MAX_TEXT_LENGTH = 2000;
    private static final int AUTH_TIMEOUT_SECONDS = 10;
    private static final String BAD_REQUEST = "BAD_REQUEST";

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
            Command command = readCommand(connection, frame);
            if (command == null) {
                return;
            }

            if (connection.identity.get() == null) {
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
                        error(connection, BAD_REQUEST,
                                "В общем чате не указывается получатель");
                        return;
                    }
                    publish(connection, sender, null, command.text());
                }
                case "PRIVATE_SEND" -> {
                    Long recipientId = command.recipientId();
                    if (recipientId == null || recipientId <= 0
                            || recipientId == sender.userId()) {
                        error(connection, BAD_REQUEST,
                                "Выбери другого пользователя");
                        return;
                    }
                    publish(connection, sender, recipientId, command.text());
                }
                default -> error(connection, BAD_REQUEST, "Неизвестный тип сообщения");
            }
        } catch (RuntimeException ex) {
            // Не логируем JWT, содержимое сообщений или тело входного кадра.
            log.error("Chat processing failed: {}", ex.getClass().getSimpleName());
            close(connection, CloseStatus.SERVER_ERROR);
        }
    }

    private Command readCommand(Connection connection, TextMessage frame) {
        try {
            Command command = mapper.readValue(frame.getPayload(), Command.class);
            if (command != null && command.type() != null) {
                return command;
            }
        } catch (JsonProcessingException ex) {
            // Не логируем содержимое кадра: в нём может быть JWT.
        }

        invalidFrame(connection);
        return null;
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
                connection.identity.set(new Identity(userId, command.token(), expiresAt));
            }
        } catch (JwtException | IllegalArgumentException ex) {
            rejectAuthentication(connection);
        }
    }

    private Identity validIdentity(Connection connection) {
        Identity identity = connection.identity.get();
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
        if (rawText == null || rawText.isBlank() || rawText.length() > MAX_TEXT_LENGTH) {
            error(source, BAD_REQUEST, "Сообщение должно содержать от 1 до 2000 символов");
            return;
        }

        var event = new ChatMessage(
                recipientId == null ? "GROUP_MESSAGE" : "PRIVATE_MESSAGE",
                UUID.randomUUID().toString(),
                sender.userId(),
                recipientId,
                rawText.strip(),
                clock.instant().toString()
        );

        if (recipientId == null) {
            broadcast(source, event);
        } else {
            sendPrivateMessage(source, sender.userId(), recipientId, event);
        }
    }

    private void broadcast(Connection source, ChatMessage event) {
        for (Connection target : connections.values()) {
            if (target == source || validIdentity(target) != null) {
                send(target, event);
            }
        }
    }

    private void sendPrivateMessage(
            Connection source, long senderId, long recipientId, ChatMessage event
    ) {
        boolean delivered = sendToUser(recipientId, source, event);
        if (!delivered) {
            error(source, "RECIPIENT_UNAVAILABLE", "Получатель сейчас недоступен");
            return;
        }

        send(source, event);
        sendToUser(senderId, source, event);
    }

    private boolean sendToUser(long userId, Connection excluded, ChatMessage event) {
        boolean delivered = false;
        for (Connection target : connections.values()) {
            Identity identity = target.identity.get();
            if (target != excluded && identity != null && identity.userId() == userId
                    && validIdentity(target) != null && send(target, event)) {
                delivered = true;
            }
        }
        return delivered;
    }

    private void invalidFrame(Connection connection) {
        if (connection.identity.get() == null) {
            rejectAuthentication(connection);
        } else {
            error(connection, BAD_REQUEST, "Некорректный JSON или тип сообщения");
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
            Identity identity = connection.identity.get();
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
        private final AtomicReference<Identity> identity = new AtomicReference<>();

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