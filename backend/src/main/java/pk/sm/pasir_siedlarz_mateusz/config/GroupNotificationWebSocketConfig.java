package pk.sm.pasir_siedlarz_mateusz.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class GroupNotificationWebSocketConfig implements WebSocketConfigurer {

    private final GroupNotificationWebSocketHandler groupNotificationWebSocketHandler;

    public GroupNotificationWebSocketConfig(GroupNotificationWebSocketHandler groupNotificationWebSocketHandler) {
        this.groupNotificationWebSocketHandler = groupNotificationWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(groupNotificationWebSocketHandler, "/ws/group-notifications")
                .setAllowedOrigins(
                        "http://localhost:5173",
                        "http://localhost:5174"
                );
    }
}