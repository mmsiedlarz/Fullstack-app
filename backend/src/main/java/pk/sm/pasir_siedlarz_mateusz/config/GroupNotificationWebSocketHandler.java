package pk.sm.pasir_siedlarz_mateusz.config;

import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import pk.sm.pasir_siedlarz_mateusz.repository.UserRepository;
import pk.sm.pasir_siedlarz_mateusz.security.JwtUtil;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class GroupNotificationWebSocketHandler extends TextWebSocketHandler {

    private static final String EMAIL_ATTRIBUTE = "email";

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    private final Map<String, Set<WebSocketSession>> sessionsByEmail = new ConcurrentHashMap<>();

    public GroupNotificationWebSocketHandler(
            JwtUtil jwtUtil,
            UserRepository userRepository,
            ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = extractToken(session.getUri());

        if (token == null || !jwtUtil.validateToken(token)) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        String email = jwtUtil.extractUsername(token);

        if (userRepository.findByEmail(email).isEmpty()) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        session.getAttributes().put(EMAIL_ATTRIBUTE, email);

        sessionsByEmail
                .computeIfAbsent(email, key -> ConcurrentHashMap.newKeySet())
                .add(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        removeSession(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        removeSession(session);
    }

    public void sendToUser(String email, Map<String, Object> payload) {
        Set<WebSocketSession> userSessions = sessionsByEmail.get(email);

        if (userSessions == null || userSessions.isEmpty()) {
            return;
        }

        try {
            String json = objectMapper.writeValueAsString(payload);
            TextMessage message = new TextMessage(json);

            for (WebSocketSession session : userSessions) {
                if (session.isOpen()) {
                    session.sendMessage(message);
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Nie udało się wysłać powiadomienia WebSocket.", exception);
        }
    }

    public void sendToUsers(Collection<String> emails, Map<String, Object> payload) {
        for (String email : emails) {
            sendToUser(email, payload);
        }
    }

    private void removeSession(WebSocketSession session) {
        Object email = session.getAttributes().get(EMAIL_ATTRIBUTE);

        if (email == null) {
            return;
        }

        Set<WebSocketSession> userSessions = sessionsByEmail.get(email.toString());

        if (userSessions != null) {
            userSessions.remove(session);

            if (userSessions.isEmpty()) {
                sessionsByEmail.remove(email.toString());
            }
        }
    }

    private String extractToken(URI uri) {
        if (uri == null || uri.getQuery() == null) {
            return null;
        }

        String[] queryParams = uri.getQuery().split("&");

        for (String queryParam : queryParams) {
            String[] pair = queryParam.split("=", 2);

            if (pair.length == 2 && "token".equals(pair[0])) {
                return URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            }
        }

        return null;
    }
}