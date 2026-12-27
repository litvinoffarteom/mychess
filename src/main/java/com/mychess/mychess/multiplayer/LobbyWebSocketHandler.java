package com.mychess.mychess.multiplayer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Broadcasts the public lobby game list to connected clients. */
@Component
public class LobbyWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(LobbyWebSocketHandler.class);
    private static final int SEND_TIME_LIMIT_MS = 10_000;
    private static final int BUFFER_SIZE_LIMIT_BYTES = 512 * 1024;

    private final MultiplayerService multiplayerService;
    private final JsonMapper jsonMapper;
    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();

    public LobbyWebSocketHandler(MultiplayerService multiplayerService, JsonMapper jsonMapper) {
        this.multiplayerService = multiplayerService;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        WebSocketSession decorated = new ConcurrentWebSocketSessionDecorator(
                session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT_BYTES);
        session.getAttributes().put("decorated", decorated);
        sessions.add(decorated);
        sendLobby(decorated);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Object decorated = session.getAttributes().get("decorated");
        sessions.remove(decorated instanceof WebSocketSession ws ? ws : session);
    }

    @EventListener
    public void onLobbyUpdated(MultiplayerEvents.LobbyUpdated event) {
        for (WebSocketSession session : sessions) {
            sendLobby(session);
        }
    }

    private void sendLobby(WebSocketSession session) {
        if (!session.isOpen()) {
            return;
        }
        try {
            String payload = jsonMapper.writeValueAsString(Map.of(
                    "type", "lobby",
                    "games", multiplayerService.listPublicGames()));
            session.sendMessage(new TextMessage(payload));
        } catch (IOException | RuntimeException exception) {
            log.debug("Failed to send lobby update", exception);
        }
    }
}
