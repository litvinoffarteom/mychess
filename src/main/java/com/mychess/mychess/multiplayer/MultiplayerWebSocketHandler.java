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
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Real-time channel for a single multiplayer game. */
@Component
public class MultiplayerWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MultiplayerWebSocketHandler.class);
    private static final String GAME_ID_ATTR = "gameId";
    private static final String TOKEN_ATTR = "token";
    private static final int SEND_TIME_LIMIT_MS = 10_000;
    private static final int BUFFER_SIZE_LIMIT_BYTES = 512 * 1024;

    private final MultiplayerService multiplayerService;
    private final JsonMapper jsonMapper;
    private final Map<String, Set<WebSocketSession>> sessionsByGame = new ConcurrentHashMap<>();

    public MultiplayerWebSocketHandler(MultiplayerService multiplayerService, JsonMapper jsonMapper) {
        this.multiplayerService = multiplayerService;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Map<String, String> params = queryParams(session);
        String gameId = params.get("gameId");
        String token = params.get("token");
        if (gameId == null || token == null) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("gameId and token are required"));
            return;
        }
        if (multiplayerService.findView(gameId, token).isEmpty()) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Game not found or access denied"));
            return;
        }
        session.getAttributes().put(GAME_ID_ATTR, gameId);
        session.getAttributes().put(TOKEN_ATTR, token);
        WebSocketSession decorated = new ConcurrentWebSocketSessionDecorator(
                session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT_BYTES);
        session.getAttributes().put("decorated", decorated);
        sessionsByGame.computeIfAbsent(gameId, key -> ConcurrentHashMap.newKeySet()).add(decorated);
        multiplayerService.connect(gameId, token, session.getId());
        sendState(decorated, gameId, token);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String gameId = (String) session.getAttributes().get(GAME_ID_ATTR);
        String token = (String) session.getAttributes().get(TOKEN_ATTR);
        WebSocketSession decorated = decorated(session);
        if (gameId == null || token == null) {
            return;
        }
        JsonNode root;
        try {
            root = jsonMapper.readTree(message.getPayload());
        } catch (RuntimeException exception) {
            sendError(decorated, "Некорректное сообщение");
            return;
        }
        String type = root.path("type").asString("");
        try {
            switch (type) {
                case "move" -> multiplayerService.move(gameId, token, new MultiplayerMoveRequest(
                        intOrNull(root, "fromRow"),
                        intOrNull(root, "fromCol"),
                        intOrNull(root, "toRow"),
                        intOrNull(root, "toCol"),
                        promotionOrNull(root)));
                case "resign" -> multiplayerService.resign(gameId, token);
                case "drawOffer" -> multiplayerService.offerDraw(gameId, token);
                case "drawAccept" -> multiplayerService.acceptDraw(gameId, token);
                case "drawDecline" -> multiplayerService.declineDraw(gameId, token);
                case "takebackRequest" -> multiplayerService.requestTakeback(gameId, token);
                case "takebackAccept" -> multiplayerService.acceptTakeback(gameId, token);
                case "takebackDecline" -> multiplayerService.declineTakeback(gameId, token);
                case "rematch" -> multiplayerService.rematch(gameId, token);
                case "ping" -> send(decorated, Map.of("type", "pong"));
                default -> sendError(decorated, "Неизвестная команда");
            }
        } catch (RuntimeException exception) {
            sendError(decorated, exception.getMessage() == null ? "Ошибка запроса" : exception.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String gameId = (String) session.getAttributes().get(GAME_ID_ATTR);
        String token = (String) session.getAttributes().get(TOKEN_ATTR);
        WebSocketSession decorated = decorated(session);
        if (gameId != null) {
            Set<WebSocketSession> sessions = sessionsByGame.get(gameId);
            if (sessions != null) {
                sessions.remove(decorated);
                if (sessions.isEmpty()) {
                    sessionsByGame.remove(gameId);
                }
            }
        }
        if (gameId != null && token != null) {
            multiplayerService.disconnect(gameId, token, session.getId());
        }
    }

    @EventListener
    public void onGameUpdated(MultiplayerEvents.GameUpdated event) {
        broadcast(event.gameId());
    }

    @EventListener
    public void onGameDeleted(MultiplayerEvents.GameDeleted event) {
        Set<WebSocketSession> sessions = sessionsByGame.remove(event.gameId());
        if (sessions == null) {
            return;
        }
        for (WebSocketSession session : sessions) {
            try {
                session.close(CloseStatus.GOING_AWAY.withReason("Game expired"));
            } catch (IOException exception) {
                log.debug("Failed to close session for expired game {}", event.gameId(), exception);
            }
        }
    }

    private void broadcast(String gameId) {
        Set<WebSocketSession> sessions = sessionsByGame.get(gameId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        for (WebSocketSession session : sessions) {
            String token = (String) session.getAttributes().get(TOKEN_ATTR);
            if (token == null) {
                continue;
            }
            multiplayerService.findView(gameId, token)
                    .ifPresent(view -> send(decorated(session), Map.of("type", "state", "game", view)));
        }
    }

    private void sendState(WebSocketSession session, String gameId, String token) {
        multiplayerService.findView(gameId, token)
                .ifPresent(view -> send(session, Map.of("type", "state", "game", view)));
    }

    private void sendError(WebSocketSession session, String message) {
        send(session, Map.of("type", "error", "message", message));
    }

    private void send(WebSocketSession session, Object payload) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(jsonMapper.writeValueAsString(payload)));
        } catch (IOException | RuntimeException exception) {
            log.debug("Failed to send websocket message", exception);
        }
    }

    private static WebSocketSession decorated(WebSocketSession session) {
        Object decorated = session.getAttributes().get("decorated");
        return decorated instanceof WebSocketSession ws ? ws : session;
    }

    private static Map<String, String> queryParams(WebSocketSession session) {
        Map<String, String> params = new java.util.HashMap<>();
        if (session.getUri() == null) {
            return params;
        }
        UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams()
                .forEach((key, values) -> {
                    if (values != null && !values.isEmpty()) {
                        params.put(key, values.getFirst());
                    }
                });
        return params;
    }

    private static Integer intOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asInt();
    }

    private static com.mychess.mychess.piece.PieceType promotionOrNull(JsonNode node) {
        JsonNode value = node.get("promotion");
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asString("");
        if (text.isBlank()) {
            return null;
        }
        try {
            return com.mychess.mychess.piece.PieceType.valueOf(text);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unknown promotion piece: " + text);
        }
    }
}
