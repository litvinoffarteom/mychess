package com.mychess.mychess.multiplayer;

import com.mychess.mychess.game.ChessGame;
import com.mychess.mychess.game.GameState;
import com.mychess.mychess.piece.Color;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Manages public and private multiplayer chess games. */
@Service
public class MultiplayerService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int GAME_ID_LENGTH = 8;
    private static final int JOIN_CODE_LENGTH = 6;
    private static final int MAX_PLAYER_NAME_LENGTH = 24;
    private static final int MAX_GAME_NAME_LENGTH = 40;
    private static final int MIN_INITIAL_SECONDS = 10;
    private static final int MAX_INITIAL_SECONDS = 7200;
    private static final int MAX_INCREMENT_SECONDS = 60;
    private static final Duration WAITING_TTL = Duration.ofMinutes(30);
    private static final Duration FINISHED_TTL = Duration.ofHours(1);
    private static final Duration ABANDONED_TTL = Duration.ofMinutes(30);

    private final Map<String, MultiplayerGame> games = new ConcurrentHashMap<>();
    private final Map<String, String> codeToGameId = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final ApplicationEventPublisher events;
    private final Object lock = new Object();

    public MultiplayerService(ApplicationEventPublisher events) {
        this.events = events;
    }

    public MultiplayerJoinResponse createGame(CreateGameRequest request) {
        String playerName = sanitizePlayerName(request == null ? null : request.playerName());
        GameVisibility visibility = request == null || request.visibility() == null
                ? GameVisibility.PUBLIC
                : request.visibility();
        String gameName = sanitizeGameName(request == null ? null : request.name(), playerName);
        TimeControl timeControl = parseTimeControl(request);

        MultiplayerGame game;
        MultiplayerJoinResponse response;
        synchronized (lock) {
            String id = generateUniqueId();
            String joinCode = visibility == GameVisibility.PRIVATE ? generateUniqueCode() : null;
            PlayerSlot white = new PlayerSlot(UUID.randomUUID().toString(), playerName);
            game = new MultiplayerGame(id, gameName, visibility, joinCode, white, timeControl);
            games.put(id, game);
            if (joinCode != null) {
                codeToGameId.put(joinCode, id);
            }
            response = new MultiplayerJoinResponse(white.token, view(game, white.token));
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        events.publishEvent(new MultiplayerEvents.LobbyUpdated());
        return response;
    }

    public MultiplayerJoinResponse joinGame(String gameId, String playerName, String token, String code) {
        MultiplayerGame game;
        MultiplayerJoinResponse response;
        synchronized (lock) {
            game = requireGame(gameId);
            if (game.visibility == GameVisibility.PRIVATE
                    && findSlot(game, token) == null
                    && !matchesCode(game, code)) {
                throw new GameAccessDeniedException("Неверный код приглашения");
            }
            response = joinLocked(game, playerName, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        events.publishEvent(new MultiplayerEvents.LobbyUpdated());
        return response;
    }

    public MultiplayerJoinResponse joinByCode(String code, String playerName, String token) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Укажите код приглашения");
        }
        String gameId;
        synchronized (lock) {
            gameId = codeToGameId.get(normalized);
            if (gameId == null) {
                throw new GameNotFoundException("Партия с таким кодом не найдена");
            }
        }
        return joinGame(gameId, playerName, token, normalized);
    }

    public List<GameSummary> listPublicGames() {
        Instant now = Instant.now();
        synchronized (lock) {
            games.values().forEach(game -> applyClock(game, now));
            return games.values().stream()
                    .filter(game -> game.visibility == GameVisibility.PUBLIC)
                    .filter(game -> game.status == GameStatus.WAITING || game.status == GameStatus.ACTIVE)
                    .sorted(Comparator
                            .comparingInt((MultiplayerGame game) -> game.status == GameStatus.WAITING ? 0 : 1)
                            .thenComparing(game -> game.createdAt, Comparator.reverseOrder()))
                    .map(this::summary)
                    .toList();
        }
    }

    public MultiplayerGameView getView(String gameId, String token) {
        synchronized (lock) {
            MultiplayerGame game = requireGame(gameId);
            if (game.visibility == GameVisibility.PRIVATE && findSlot(game, token) == null) {
                throw new GameAccessDeniedException("Доступ к приватной партии запрещён");
            }
            return view(game, token);
        }
    }

    public Optional<MultiplayerGameView> findView(String gameId, String token) {
        synchronized (lock) {
            MultiplayerGame game = games.get(gameId);
            if (game == null) {
                return Optional.empty();
            }
            if (game.visibility == GameVisibility.PRIVATE && findSlot(game, token) == null) {
                return Optional.empty();
            }
            return Optional.of(view(game, token));
        }
    }

    public MultiplayerGameView move(String gameId, String token, MultiplayerMoveRequest request) {
        if (request == null || request.fromRow() == null || request.fromCol() == null
                || request.toRow() == null || request.toCol() == null) {
            throw new IllegalArgumentException("Move coordinates are required");
        }
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия ещё не началась или уже завершена");
            }
            Color color = colorOf(game, slot);
            if (game.chess.getSideToMove() != color) {
                throw new IllegalArgumentException("Сейчас ход соперника");
            }
            GameState state = game.chess.move(request.fromRow(), request.fromCol(),
                    request.toRow(), request.toCol(), request.promotion());
            game.drawOfferBy = null;
            game.takebackRequestedBy = null;
            game.lastActivityAt = now;
            game.version++;
            syncStatus(game, state, now);
            if (game.status == GameStatus.ACTIVE) {
                switchClock(game, now);
            }
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView resign(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия не активна");
            }
            Color color = colorOf(game, slot);
            finish(game, color == Color.WHITE ? "BLACK_WINS" : "WHITE_WINS", "RESIGNATION", now);
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView offerDraw(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия не активна");
            }
            Color color = colorOf(game, slot);
            if (game.drawOfferBy != null) {
                if (game.drawOfferBy == color) {
                    throw new GameConflictException("Вы уже предложили ничью");
                }
                throw new GameConflictException("Соперник уже предложил ничью");
            }
            game.drawOfferBy = color;
            game.takebackRequestedBy = null;
            game.lastActivityAt = now;
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView requestTakeback(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия не активна");
            }
            Color color = colorOf(game, slot);
            if (game.chess.getMoveCount() == 0) {
                throw new GameConflictException("Нет ходов для возврата");
            }
            if (game.chess.getSideToMove() == color) {
                throw new GameConflictException("Возврат хода доступен только после вашего хода");
            }
            if (game.takebackRequestedBy != null) {
                if (game.takebackRequestedBy == color) {
                    throw new GameConflictException("Вы уже запросили возврат хода");
                }
                throw new GameConflictException("Соперник уже запросил возврат хода");
            }
            game.takebackRequestedBy = color;
            game.drawOfferBy = null;
            game.lastActivityAt = now;
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView acceptTakeback(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия не активна");
            }
            Color color = colorOf(game, slot);
            if (game.takebackRequestedBy == null || game.takebackRequestedBy == color) {
                throw new GameConflictException("Соперник не запрашивал возврат хода");
            }
            game.chess.undo();
            game.takebackRequestedBy = null;
            game.drawOfferBy = null;
            undoClock(game, now);
            game.lastActivityAt = now;
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView declineTakeback(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия не активна");
            }
            Color color = colorOf(game, slot);
            if (game.takebackRequestedBy == null || game.takebackRequestedBy == color) {
                throw new GameConflictException("Соперник не запрашивал возврат хода");
            }
            game.takebackRequestedBy = null;
            game.lastActivityAt = now;
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView acceptDraw(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия не активна");
            }
            Color color = colorOf(game, slot);
            if (game.drawOfferBy == null || game.drawOfferBy == color) {
                throw new GameConflictException("Соперник не предлагал ничью");
            }
            finish(game, "DRAW", "AGREEMENT", now);
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView declineDraw(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            applyClock(game, now);
            if (game.status != GameStatus.ACTIVE) {
                throw new GameConflictException("Партия не активна");
            }
            Color color = colorOf(game, slot);
            if (game.drawOfferBy == null || game.drawOfferBy == color) {
                throw new GameConflictException("Соперник не предлагал ничью");
            }
            game.drawOfferBy = null;
            game.lastActivityAt = now;
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public MultiplayerGameView rematch(String gameId, String token) {
        MultiplayerGame game;
        MultiplayerGameView view;
        synchronized (lock) {
            game = requireGame(gameId);
            PlayerSlot slot = requirePlayer(game, token);
            Instant now = Instant.now();
            if (game.status != GameStatus.FINISHED) {
                throw new GameConflictException("Реванш доступен только после завершения партии");
            }
            Color color = colorOf(game, slot);
            game.rematchRequests.add(color);
            if (game.rematchRequests.size() == 2) {
                PlayerSlot previousWhite = game.white;
                game.white = game.black;
                game.black = previousWhite;
                game.chess.reset();
                game.status = GameStatus.ACTIVE;
                game.result = null;
                game.resultReason = null;
                game.drawOfferBy = null;
                game.takebackRequestedBy = null;
                game.rematchRequests.clear();
                resetClock(game, now);
            }
            game.lastActivityAt = now;
            game.version++;
            view = view(game, token);
        }
        events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
        return view;
    }

    public void connect(String gameId, String token, String sessionId) {
        boolean changed = false;
        synchronized (lock) {
            MultiplayerGame game = games.get(gameId);
            if (game == null) {
                return;
            }
            PlayerSlot slot = findSlot(game, token);
            if (slot == null) {
                return;
            }
            changed = slot.sessions.add(sessionId);
            if (changed) {
                game.version++;
            }
        }
        if (changed) {
            events.publishEvent(new MultiplayerEvents.GameUpdated(gameId));
        }
    }

    public void disconnect(String gameId, String token, String sessionId) {
        boolean changed = false;
        synchronized (lock) {
            MultiplayerGame game = games.get(gameId);
            if (game == null) {
                return;
            }
            PlayerSlot slot = findSlot(game, token);
            if (slot == null) {
                return;
            }
            changed = slot.sessions.remove(sessionId);
            if (changed) {
                game.version++;
            }
        }
        if (changed) {
            events.publishEvent(new MultiplayerEvents.GameUpdated(gameId));
        }
    }

    public void tickClocks() {
        Instant now = Instant.now();
        synchronized (lock) {
            games.values().forEach(game -> applyClock(game, now));
        }
    }

    public void cleanupStaleGames() {
        Instant now = Instant.now();
        List<String> removed = new ArrayList<>();
        synchronized (lock) {
            games.values().forEach(game -> applyClock(game, now));
            Iterator<Map.Entry<String, MultiplayerGame>> iterator = games.entrySet().iterator();
            while (iterator.hasNext()) {
                MultiplayerGame game = iterator.next().getValue();
                boolean stale = switch (game.status) {
                    case WAITING -> game.lastActivityAt.plus(WAITING_TTL).isBefore(now);
                    case FINISHED -> game.lastActivityAt.plus(FINISHED_TTL).isBefore(now);
                    case ACTIVE -> !game.white.connected()
                            && (game.black == null || !game.black.connected())
                            && game.lastActivityAt.plus(ABANDONED_TTL).isBefore(now);
                };
                if (stale) {
                    iterator.remove();
                    if (game.joinCode != null) {
                        codeToGameId.remove(game.joinCode);
                    }
                    removed.add(game.id);
                }
            }
        }
        for (String gameId : removed) {
            events.publishEvent(new MultiplayerEvents.GameDeleted(gameId));
        }
        if (!removed.isEmpty()) {
            events.publishEvent(new MultiplayerEvents.LobbyUpdated());
        }
    }

    private MultiplayerJoinResponse joinLocked(MultiplayerGame game, String playerName, String token) {
        PlayerSlot existing = findSlot(game, token);
        if (existing != null) {
            return new MultiplayerJoinResponse(existing.token, view(game, existing.token));
        }
        if (game.status == GameStatus.FINISHED) {
            throw new GameConflictException("Партия уже завершена");
        }
        if (game.black != null) {
            throw new GameConflictException("Партия уже заполнена");
        }
        Instant now = Instant.now();
        PlayerSlot black = new PlayerSlot(UUID.randomUUID().toString(), sanitizePlayerName(playerName));
        game.black = black;
        game.status = GameStatus.ACTIVE;
        game.lastActivityAt = now;
        game.version++;
        resetClock(game, now);
        return new MultiplayerJoinResponse(black.token, view(game, black.token));
    }

    private void syncStatus(MultiplayerGame game, GameState state, Instant now) {
        if (state.checkmate()) {
            finish(game, state.result(), "CHECKMATE", now);
        } else if (state.stalemate()) {
            finish(game, "DRAW", "STALEMATE", now);
        }
    }

    private void finish(MultiplayerGame game, String result, String reason, Instant now) {
        game.status = GameStatus.FINISHED;
        game.result = result;
        game.resultReason = reason;
        game.drawOfferBy = null;
        game.takebackRequestedBy = null;
        game.clockRunning = false;
        game.clockActiveColor = null;
        game.lastActivityAt = now;
    }

    private void resetClock(MultiplayerGame game, Instant now) {
        long initialMs = game.timeControl.initialSeconds() * 1000L;
        game.whiteRemainingMs = initialMs;
        game.blackRemainingMs = initialMs;
        if (game.timeControl.isUnlimited()) {
            game.clockRunning = false;
            game.clockActiveColor = null;
        } else {
            game.clockRunning = true;
            game.clockActiveColor = Color.WHITE;
            game.clockStartedAt = now.toEpochMilli();
        }
    }

    private void switchClock(MultiplayerGame game, Instant now) {
        if (game.timeControl.isUnlimited()) {
            return;
        }
        Color mover = game.chess.getSideToMove() == Color.WHITE ? Color.BLACK : Color.WHITE;
        long incrementMs = game.timeControl.incrementSeconds() * 1000L;
        if (mover == Color.WHITE) {
            game.whiteRemainingMs += incrementMs;
        } else {
            game.blackRemainingMs += incrementMs;
        }
        game.clockActiveColor = game.chess.getSideToMove();
        game.clockStartedAt = now.toEpochMilli();
        game.clockRunning = true;
    }

    private void undoClock(MultiplayerGame game, Instant now) {
        if (game.timeControl.isUnlimited()) {
            return;
        }
        Color mover = game.chess.getSideToMove();
        long incrementMs = game.timeControl.incrementSeconds() * 1000L;
        if (mover == Color.WHITE) {
            game.whiteRemainingMs = Math.max(0, game.whiteRemainingMs - incrementMs);
        } else {
            game.blackRemainingMs = Math.max(0, game.blackRemainingMs - incrementMs);
        }
        game.clockActiveColor = mover;
        game.clockStartedAt = now.toEpochMilli();
        game.clockRunning = true;
    }

    private boolean applyClock(MultiplayerGame game, Instant now) {
        if (!game.clockRunning || game.clockActiveColor == null) {
            return false;
        }
        long nowMs = now.toEpochMilli();
        long elapsed = Math.max(0, nowMs - game.clockStartedAt);
        if (elapsed == 0) {
            return false;
        }
        if (game.clockActiveColor == Color.WHITE) {
            game.whiteRemainingMs = Math.max(0, game.whiteRemainingMs - elapsed);
        } else {
            game.blackRemainingMs = Math.max(0, game.blackRemainingMs - elapsed);
        }
        game.clockStartedAt = nowMs;
        long remaining = game.clockActiveColor == Color.WHITE
                ? game.whiteRemainingMs
                : game.blackRemainingMs;
        if (remaining <= 0) {
            Color loser = game.clockActiveColor;
            finish(game, loser == Color.WHITE ? "BLACK_WINS" : "WHITE_WINS", "TIMEOUT", now);
            game.version++;
            events.publishEvent(new MultiplayerEvents.GameUpdated(game.id));
            events.publishEvent(new MultiplayerEvents.LobbyUpdated());
            return true;
        }
        return false;
    }

    private ClockDto clockDto(MultiplayerGame game, Instant now) {
        long nowMs = now.toEpochMilli();
        long white = game.whiteRemainingMs;
        long black = game.blackRemainingMs;
        if (game.clockRunning && game.clockActiveColor != null) {
            long elapsed = Math.max(0, nowMs - game.clockStartedAt);
            if (game.clockActiveColor == Color.WHITE) {
                white = Math.max(0, white - elapsed);
            } else {
                black = Math.max(0, black - elapsed);
            }
        }
        return new ClockDto(white, black, game.clockActiveColor, game.clockRunning, nowMs);
    }

    private MultiplayerGameView view(MultiplayerGame game, String token) {
        Instant now = Instant.now();
        applyClock(game, now);
        PlayerSlot slot = findSlot(game, token);
        Color yourColor = slot == null ? null : colorOf(game, slot);
        return new MultiplayerGameView(
                game.id,
                game.name,
                game.visibility,
                slot == null ? null : game.joinCode,
                game.status,
                game.white.name,
                game.black == null ? null : game.black.name,
                game.white.connected(),
                game.black != null && game.black.connected(),
                yourColor,
                game.result,
                game.resultReason,
                yourColor != null && game.drawOfferBy == yourColor,
                yourColor != null && game.drawOfferBy != null && game.drawOfferBy != yourColor,
                yourColor != null && game.takebackRequestedBy == yourColor,
                yourColor != null && game.takebackRequestedBy != null && game.takebackRequestedBy != yourColor,
                yourColor != null && game.rematchRequests.contains(yourColor),
                yourColor != null && game.rematchRequests.contains(opposite(yourColor)),
                game.version,
                game.timeControl,
                clockDto(game, now),
                game.chess.getState()
        );
    }

    private GameSummary summary(MultiplayerGame game) {
        return new GameSummary(
                game.id,
                game.name,
                game.visibility,
                game.status,
                game.white.name,
                game.black == null ? null : game.black.name,
                game.chess.getMoveCount(),
                game.timeControl
        );
    }

    private MultiplayerGame requireGame(String gameId) {
        MultiplayerGame game = gameId == null ? null : games.get(gameId);
        if (game == null) {
            throw new GameNotFoundException("Партия не найдена");
        }
        return game;
    }

    private PlayerSlot requirePlayer(MultiplayerGame game, String token) {
        PlayerSlot slot = findSlot(game, token);
        if (slot == null) {
            throw new GameAccessDeniedException("Вы не участвуете в этой партии");
        }
        return slot;
    }

    private PlayerSlot findSlot(MultiplayerGame game, String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        if (game.white.token.equals(token)) {
            return game.white;
        }
        if (game.black != null && game.black.token.equals(token)) {
            return game.black;
        }
        return null;
    }

    private Color colorOf(MultiplayerGame game, PlayerSlot slot) {
        return slot == game.white ? Color.WHITE : Color.BLACK;
    }

    private boolean matchesCode(MultiplayerGame game, String code) {
        return game.joinCode != null && code != null && game.joinCode.equalsIgnoreCase(code.trim());
    }

    private TimeControl parseTimeControl(CreateGameRequest request) {
        if (request == null) {
            return TimeControl.UNLIMITED;
        }
        Integer initial = request.initialSeconds();
        Integer increment = request.incrementSeconds();
        if (initial == null || initial == 0) {
            if (increment != null && increment > 0) {
                throw new IllegalArgumentException("Инкремент невозможен без контроля времени");
            }
            return TimeControl.UNLIMITED;
        }
        if (initial < MIN_INITIAL_SECONDS || initial > MAX_INITIAL_SECONDS) {
            throw new IllegalArgumentException(
                    "Начальное время должно быть от " + MIN_INITIAL_SECONDS + " секунд до "
                            + (MAX_INITIAL_SECONDS / 60) + " минут");
        }
        int inc = increment == null ? 0 : increment;
        if (inc < 0 || inc > MAX_INCREMENT_SECONDS) {
            throw new IllegalArgumentException(
                    "Инкремент должен быть от 0 до " + MAX_INCREMENT_SECONDS + " секунд");
        }
        return new TimeControl(initial, inc);
    }

    private String sanitizePlayerName(String name) {
        if (name == null) {
            return "Игрок";
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return "Игрок";
        }
        return trimmed.length() > MAX_PLAYER_NAME_LENGTH
                ? trimmed.substring(0, MAX_PLAYER_NAME_LENGTH)
                : trimmed;
    }

    private String sanitizeGameName(String name, String playerName) {
        if (name == null || name.isBlank()) {
            return "Партия " + playerName;
        }
        String trimmed = name.trim();
        return trimmed.length() > MAX_GAME_NAME_LENGTH
                ? trimmed.substring(0, MAX_GAME_NAME_LENGTH)
                : trimmed;
    }

    private String generateUniqueId() {
        String id;
        do {
            id = randomCode(GAME_ID_LENGTH);
        } while (games.containsKey(id));
        return id;
    }

    private String generateUniqueCode() {
        String code;
        do {
            code = randomCode(JOIN_CODE_LENGTH);
        } while (codeToGameId.containsKey(code));
        return code;
    }

    private String randomCode(int length) {
        StringBuilder builder = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            builder.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return builder.toString();
    }

    private static Color opposite(Color color) {
        return color == Color.WHITE ? Color.BLACK : Color.WHITE;
    }

    private static final class PlayerSlot {
        private final String token;
        private final String name;
        private final Set<String> sessions = ConcurrentHashMap.newKeySet();

        private PlayerSlot(String token, String name) {
            this.token = token;
            this.name = name;
        }

        private boolean connected() {
            return !sessions.isEmpty();
        }
    }

    private static final class MultiplayerGame {
        private final String id;
        private final String name;
        private final GameVisibility visibility;
        private final String joinCode;
        private final TimeControl timeControl;
        private final ChessGame chess = new ChessGame();
        private PlayerSlot white;
        private PlayerSlot black;
        private GameStatus status = GameStatus.WAITING;
        private String result;
        private String resultReason;
        private Color drawOfferBy;
        private Color takebackRequestedBy;
        private final Set<Color> rematchRequests = EnumSet.noneOf(Color.class);
        private final Instant createdAt = Instant.now();
        private Instant lastActivityAt = Instant.now();
        private long version;
        private long whiteRemainingMs;
        private long blackRemainingMs;
        private Color clockActiveColor;
        private long clockStartedAt;
        private boolean clockRunning;

        private MultiplayerGame(String id, String name, GameVisibility visibility,
                                String joinCode, PlayerSlot white, TimeControl timeControl) {
            this.id = id;
            this.name = name;
            this.visibility = visibility;
            this.joinCode = joinCode;
            this.white = white;
            this.timeControl = timeControl;
            long initialMs = timeControl.initialSeconds() * 1000L;
            this.whiteRemainingMs = initialMs;
            this.blackRemainingMs = initialMs;
        }
    }
}
