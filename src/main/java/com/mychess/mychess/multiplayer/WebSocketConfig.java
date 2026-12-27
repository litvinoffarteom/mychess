package com.mychess.mychess.multiplayer;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final MultiplayerWebSocketHandler multiplayerWebSocketHandler;
    private final LobbyWebSocketHandler lobbyWebSocketHandler;

    public WebSocketConfig(MultiplayerWebSocketHandler multiplayerWebSocketHandler,
                           LobbyWebSocketHandler lobbyWebSocketHandler) {
        this.multiplayerWebSocketHandler = multiplayerWebSocketHandler;
        this.lobbyWebSocketHandler = lobbyWebSocketHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(multiplayerWebSocketHandler, "/ws/multiplayer")
                .setAllowedOriginPatterns("*");
        registry.addHandler(lobbyWebSocketHandler, "/ws/lobby")
                .setAllowedOriginPatterns("*");
    }
}
