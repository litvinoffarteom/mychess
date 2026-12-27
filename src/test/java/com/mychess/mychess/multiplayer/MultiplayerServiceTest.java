package com.mychess.mychess.multiplayer;

import com.mychess.mychess.piece.Color;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MultiplayerServiceTest {

    private final List<Object> events = new ArrayList<>();
    private MultiplayerService service;

    @BeforeEach
    void setUp() {
        ApplicationEventPublisher publisher = events::add;
        service = new MultiplayerService(publisher);
    }

    @Test
    void createsPublicGameWaitingForOpponent() {
        MultiplayerJoinResponse response = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));

        assertThat(response.token()).isNotBlank();
        assertThat(response.game().status()).isEqualTo(GameStatus.WAITING);
        assertThat(response.game().visibility()).isEqualTo(GameVisibility.PUBLIC);
        assertThat(response.game().joinCode()).isNull();
        assertThat(response.game().whitePlayer()).isEqualTo("Alice");
        assertThat(response.game().blackPlayer()).isNull();
        assertThat(response.game().yourColor()).isEqualTo(Color.WHITE);
        assertThat(response.game().game().sideToMove()).isEqualTo(Color.WHITE);
    }

    @Test
    void createsPrivateGameWithJoinCode() {
        MultiplayerJoinResponse response = service.createGame(
                new CreateGameRequest("Secret", GameVisibility.PRIVATE, "Alice"));

        assertThat(response.game().visibility()).isEqualTo(GameVisibility.PRIVATE);
        assertThat(response.game().joinCode()).isNotBlank().hasSize(6);
    }

    @Test
    void publicLobbyListsOnlyPublicGames() {
        service.createGame(new CreateGameRequest("Public", GameVisibility.PUBLIC, "Alice"));
        service.createGame(new CreateGameRequest("Private", GameVisibility.PRIVATE, "Bob"));

        assertThat(service.listPublicGames())
                .extracting(GameSummary::name)
                .containsExactly("Public");
    }

    @Test
    void joiningPublicGameStartsIt() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));

        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);

        assertThat(joined.game().status()).isEqualTo(GameStatus.ACTIVE);
        assertThat(joined.game().blackPlayer()).isEqualTo("Bob");
        assertThat(joined.game().yourColor()).isEqualTo(Color.BLACK);
        assertThat(joined.token()).isNotEqualTo(created.token());
    }

    @Test
    void joiningFullGameFails() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        service.joinGame(created.game().id(), "Bob", null, null);

        assertThatThrownBy(() -> service.joinGame(created.game().id(), "Carol", null, null))
                .isInstanceOf(GameConflictException.class);
    }

    @Test
    void privateGameRequiresJoinCode() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Secret", GameVisibility.PRIVATE, "Alice"));

        assertThatThrownBy(() -> service.joinGame(created.game().id(), "Bob", null, null))
                .isInstanceOf(GameAccessDeniedException.class);
        assertThatThrownBy(() -> service.joinGame(created.game().id(), "Bob", null, "WRONG1"))
                .isInstanceOf(GameAccessDeniedException.class);

        MultiplayerJoinResponse joined = service.joinGame(
                created.game().id(), "Bob", null, created.game().joinCode());
        assertThat(joined.game().status()).isEqualTo(GameStatus.ACTIVE);
        assertThat(joined.game().yourColor()).isEqualTo(Color.BLACK);
    }

    @Test
    void joinByCodeFindsPrivateGame() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Secret", GameVisibility.PRIVATE, "Alice"));

        MultiplayerJoinResponse joined = service.joinByCode(
                created.game().joinCode().toLowerCase(), "Bob", null);

        assertThat(joined.game().id()).isEqualTo(created.game().id());
        assertThat(joined.game().yourColor()).isEqualTo(Color.BLACK);
    }

    @Test
    void privateGameViewRequiresToken() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Secret", GameVisibility.PRIVATE, "Alice"));

        assertThatThrownBy(() -> service.getView(created.game().id(), null))
                .isInstanceOf(GameAccessDeniedException.class);
        assertThat(service.getView(created.game().id(), created.token()).id())
                .isEqualTo(created.game().id());
    }

    @Test
    void movesAlternateBetweenPlayers() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);

        MultiplayerGameView afterWhite = service.move(created.game().id(), created.token(),
                new MultiplayerMoveRequest(6, 4, 4, 4, null));
        assertThat(afterWhite.game().sideToMove()).isEqualTo(Color.BLACK);
        assertThat(afterWhite.game().history()).hasSize(1);

        assertThatThrownBy(() -> service.move(created.game().id(), created.token(),
                new MultiplayerMoveRequest(1, 4, 3, 4, null)))
                .isInstanceOf(IllegalArgumentException.class);

        MultiplayerGameView afterBlack = service.move(created.game().id(), joined.token(),
                new MultiplayerMoveRequest(1, 4, 3, 4, null));
        assertThat(afterBlack.game().sideToMove()).isEqualTo(Color.WHITE);
        assertThat(afterBlack.game().history()).hasSize(2);
    }

    @Test
    void nonPlayerCannotMove() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        service.joinGame(created.game().id(), "Bob", null, null);

        assertThatThrownBy(() -> service.move(created.game().id(), "other-token",
                new MultiplayerMoveRequest(6, 4, 4, 4, null)))
                .isInstanceOf(GameAccessDeniedException.class);
    }

    @Test
    void resignFinishesGame() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        service.joinGame(created.game().id(), "Bob", null, null);

        MultiplayerGameView view = service.resign(created.game().id(), created.token());

        assertThat(view.status()).isEqualTo(GameStatus.FINISHED);
        assertThat(view.result()).isEqualTo("BLACK_WINS");
        assertThat(view.resultReason()).isEqualTo("RESIGNATION");
    }

    @Test
    void drawOfferCanBeAcceptedOrDeclined() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);

        MultiplayerGameView offered = service.offerDraw(created.game().id(), created.token());
        assertThat(offered.drawOfferedByYou()).isTrue();
        assertThat(offered.drawOfferedByOpponent()).isFalse();

        MultiplayerGameView opponentView = service.getView(created.game().id(), joined.token());
        assertThat(opponentView.drawOfferedByOpponent()).isTrue();

        MultiplayerGameView declined = service.declineDraw(created.game().id(), joined.token());
        assertThat(declined.drawOfferedByYou()).isFalse();
        assertThat(declined.drawOfferedByOpponent()).isFalse();

        service.offerDraw(created.game().id(), created.token());
        MultiplayerGameView accepted = service.acceptDraw(created.game().id(), joined.token());
        assertThat(accepted.status()).isEqualTo(GameStatus.FINISHED);
        assertThat(accepted.result()).isEqualTo("DRAW");
        assertThat(accepted.resultReason()).isEqualTo("AGREEMENT");
    }

    @Test
    void rematchSwapsColorsAndResetsBoard() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);
        service.move(created.game().id(), created.token(), new MultiplayerMoveRequest(6, 4, 4, 4, null));
        service.resign(created.game().id(), joined.token());

        MultiplayerGameView requested = service.rematch(created.game().id(), created.token());
        assertThat(requested.status()).isEqualTo(GameStatus.FINISHED);
        assertThat(requested.rematchRequestedByYou()).isTrue();

        MultiplayerGameView restarted = service.rematch(created.game().id(), joined.token());
        assertThat(restarted.status()).isEqualTo(GameStatus.ACTIVE);
        assertThat(restarted.whitePlayer()).isEqualTo("Bob");
        assertThat(restarted.blackPlayer()).isEqualTo("Alice");
        assertThat(restarted.yourColor()).isEqualTo(Color.WHITE);
        assertThat(restarted.game().history()).isEmpty();
        assertThat(restarted.game().sideToMove()).isEqualTo(Color.WHITE);
    }

    @Test
    void checkmateFinishesGame() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);
        String id = created.game().id();
        service.move(id, created.token(), new MultiplayerMoveRequest(6, 4, 4, 4, null));
        service.move(id, joined.token(), new MultiplayerMoveRequest(1, 4, 3, 4, null));
        service.move(id, created.token(), new MultiplayerMoveRequest(7, 3, 3, 7, null));
        service.move(id, joined.token(), new MultiplayerMoveRequest(0, 1, 2, 2, null));
        service.move(id, created.token(), new MultiplayerMoveRequest(7, 5, 4, 2, null));
        service.move(id, joined.token(), new MultiplayerMoveRequest(0, 6, 2, 5, null));

        MultiplayerGameView view = service.move(id, created.token(),
                new MultiplayerMoveRequest(3, 7, 1, 5, null));

        assertThat(view.status()).isEqualTo(GameStatus.FINISHED);
        assertThat(view.result()).isEqualTo("WHITE_WINS");
        assertThat(view.resultReason()).isEqualTo("CHECKMATE");
    }

    @Test
    void connectionTrackingUpdatesView() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        String id = created.game().id();

        service.connect(id, created.token(), "session-1");
        assertThat(service.getView(id, created.token()).whiteConnected()).isTrue();

        service.disconnect(id, created.token(), "session-1");
        assertThat(service.getView(id, created.token()).whiteConnected()).isFalse();
    }

    @Test
    void unlimitedGameHasStoppedClock() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);

        MultiplayerGameView view = service.getView(created.game().id(), joined.token());

        assertThat(view.timeControl().isUnlimited()).isTrue();
        assertThat(view.clock().running()).isFalse();
        assertThat(view.clock().activeColor()).isNull();
        assertThat(view.clock().whiteMs()).isZero();
        assertThat(view.clock().blackMs()).isZero();
    }

    @Test
    void timedGameStartsClockForWhiteOnJoin() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice", 300, 2));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);

        MultiplayerGameView view = service.getView(created.game().id(), joined.token());

        assertThat(view.timeControl()).isEqualTo(new TimeControl(300, 2));
        assertThat(view.clock().running()).isTrue();
        assertThat(view.clock().activeColor()).isEqualTo(Color.WHITE);
        assertThat(view.clock().whiteMs()).isBetween(299_000L, 300_000L);
        assertThat(view.clock().blackMs()).isEqualTo(300_000L);
    }

    @Test
    void moveAddsIncrementAndSwitchesClock() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice", 300, 2));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);

        MultiplayerGameView view = service.move(created.game().id(), created.token(),
                new MultiplayerMoveRequest(6, 4, 4, 4, null));

        assertThat(view.clock().activeColor()).isEqualTo(Color.BLACK);
        assertThat(view.clock().whiteMs()).isBetween(301_000L, 302_000L);
        assertThat(view.clock().blackMs()).isBetween(299_000L, 300_000L);
    }

    @Test
    void clockTimeoutFinishesGame() throws Exception {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Bullet", GameVisibility.PUBLIC, "Alice", 10, 0));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);

        Thread.sleep(10_500);
        MultiplayerGameView view = service.getView(created.game().id(), joined.token());

        assertThat(view.status()).isEqualTo(GameStatus.FINISHED);
        assertThat(view.result()).isEqualTo("BLACK_WINS");
        assertThat(view.resultReason()).isEqualTo("TIMEOUT");
        assertThat(view.clock().running()).isFalse();
        assertThat(view.clock().whiteMs()).isZero();
    }

    @Test
    void moveAfterTimeoutIsRejected() throws Exception {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Bullet", GameVisibility.PUBLIC, "Alice", 10, 0));
        service.joinGame(created.game().id(), "Bob", null, null);

        Thread.sleep(10_500);

        assertThatThrownBy(() -> service.move(created.game().id(), created.token(),
                new MultiplayerMoveRequest(6, 4, 4, 4, null)))
                .isInstanceOf(GameConflictException.class);
    }

    @Test
    void rematchResetsClock() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice", 300, 2));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);
        service.move(created.game().id(), created.token(), new MultiplayerMoveRequest(6, 4, 4, 4, null));
        service.resign(created.game().id(), joined.token());

        service.rematch(created.game().id(), created.token());
        MultiplayerGameView restarted = service.rematch(created.game().id(), joined.token());

        assertThat(restarted.status()).isEqualTo(GameStatus.ACTIVE);
        assertThat(restarted.clock().running()).isTrue();
        assertThat(restarted.clock().activeColor()).isEqualTo(Color.WHITE);
        assertThat(restarted.clock().whiteMs()).isBetween(299_000L, 300_000L);
        assertThat(restarted.clock().blackMs()).isEqualTo(300_000L);
    }

    @Test
    void rejectsInvalidTimeControl() {
        assertThatThrownBy(() -> service.createGame(
                new CreateGameRequest("Bad", GameVisibility.PUBLIC, "Alice", 5, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.createGame(
                new CreateGameRequest("Bad", GameVisibility.PUBLIC, "Alice", 300, 100)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.createGame(
                new CreateGameRequest("Bad", GameVisibility.PUBLIC, "Alice", 0, 5)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void takebackRequestAcceptedRestoresPositionAndClock() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice", 300, 2));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);
        String id = created.game().id();
        service.move(id, created.token(), new MultiplayerMoveRequest(6, 4, 4, 4, null));
        service.move(id, joined.token(), new MultiplayerMoveRequest(1, 4, 3, 4, null));

        MultiplayerGameView requested = service.requestTakeback(id, joined.token());
        assertThat(requested.takebackRequestedByYou()).isTrue();
        assertThat(requested.takebackRequestedByOpponent()).isFalse();
        assertThat(service.getView(id, created.token()).takebackRequestedByOpponent()).isTrue();

        MultiplayerGameView accepted = service.acceptTakeback(id, created.token());

        assertThat(accepted.game().history()).hasSize(1);
        assertThat(accepted.game().sideToMove()).isEqualTo(Color.BLACK);
        assertThat(accepted.game().board().get(3).get(4)).isNull();
        assertThat(accepted.game().board().get(1).get(4).type()).isEqualTo(com.mychess.mychess.piece.PieceType.PAWN);
        assertThat(accepted.takebackRequestedByYou()).isFalse();
        assertThat(accepted.takebackRequestedByOpponent()).isFalse();
        assertThat(accepted.clock().activeColor()).isEqualTo(Color.BLACK);
        assertThat(accepted.clock().blackMs()).isBetween(299_000L, 300_000L);
    }

    @Test
    void takebackRequestCanBeDeclined() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);
        String id = created.game().id();
        service.move(id, created.token(), new MultiplayerMoveRequest(6, 4, 4, 4, null));

        service.requestTakeback(id, created.token());
        MultiplayerGameView declined = service.declineTakeback(id, joined.token());

        assertThat(declined.takebackRequestedByYou()).isFalse();
        assertThat(declined.takebackRequestedByOpponent()).isFalse();
        assertThat(declined.game().history()).hasSize(1);
        assertThat(declined.game().sideToMove()).isEqualTo(Color.BLACK);
    }

    @Test
    void takebackRequestValidation() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);
        String id = created.game().id();

        assertThatThrownBy(() -> service.requestTakeback(id, created.token()))
                .isInstanceOf(GameConflictException.class);

        service.move(id, created.token(), new MultiplayerMoveRequest(6, 4, 4, 4, null));

        assertThatThrownBy(() -> service.requestTakeback(id, joined.token()))
                .isInstanceOf(GameConflictException.class);
        assertThatThrownBy(() -> service.requestTakeback(id, "other-token"))
                .isInstanceOf(GameAccessDeniedException.class);
        assertThatThrownBy(() -> service.acceptTakeback(id, created.token()))
                .isInstanceOf(GameConflictException.class);

        service.requestTakeback(id, created.token());
        assertThatThrownBy(() -> service.requestTakeback(id, created.token()))
                .isInstanceOf(GameConflictException.class);
        assertThatThrownBy(() -> service.acceptTakeback(id, created.token()))
                .isInstanceOf(GameConflictException.class);
    }

    @Test
    void moveClearsPendingTakebackRequest() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));
        MultiplayerJoinResponse joined = service.joinGame(created.game().id(), "Bob", null, null);
        String id = created.game().id();
        service.move(id, created.token(), new MultiplayerMoveRequest(6, 4, 4, 4, null));
        service.requestTakeback(id, created.token());

        MultiplayerGameView afterMove = service.move(id, joined.token(),
                new MultiplayerMoveRequest(1, 4, 3, 4, null));

        assertThat(afterMove.takebackRequestedByYou()).isFalse();
        assertThat(afterMove.takebackRequestedByOpponent()).isFalse();
        assertThat(afterMove.game().history()).hasSize(2);
    }

    @Test
    void cleanupKeepsFreshGames() {
        MultiplayerJoinResponse created = service.createGame(
                new CreateGameRequest("Blitz", GameVisibility.PUBLIC, "Alice"));

        service.cleanupStaleGames();

        assertThat(service.getView(created.game().id(), created.token()).id())
                .isEqualTo(created.game().id());
    }
}
