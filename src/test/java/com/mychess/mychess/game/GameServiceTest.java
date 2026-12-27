package com.mychess.mychess.game;

import com.mychess.mychess.piece.Color;
import com.mychess.mychess.piece.PieceType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GameServiceTest {

    @Test
    void initialStateIsReadyForWhite() {
        GameState state = new GameService().getState();

        assertThat(state.sideToMove()).isEqualTo(Color.WHITE);
        assertThat(state.legalMoves()).hasSize(20);
        assertThat(state.history()).isEmpty();
        assertThat(state.gameOver()).isFalse();
        assertThat(state.board().get(7).get(4)).isEqualTo(new PieceDto(Color.WHITE, PieceType.KING));
        assertThat(state.board().get(0).get(4)).isEqualTo(new PieceDto(Color.BLACK, PieceType.KING));
    }

    @Test
    void moveUpdatesBoardHistoryAndTurn() {
        GameService service = new GameService();

        GameState state = service.move(6, 4, 4, 4, null);

        assertThat(state.sideToMove()).isEqualTo(Color.BLACK);
        assertThat(state.board().get(4).get(4)).isEqualTo(new PieceDto(Color.WHITE, PieceType.PAWN));
        assertThat(state.board().get(6).get(4)).isNull();
        assertThat(state.history()).hasSize(1);
        assertThat(state.history().get(0).san()).isEqualTo("e4");
        assertThat(state.lastMove().fromRow()).isEqualTo(6);
    }

    @Test
    void rejectsIllegalMoves() {
        GameService service = new GameService();

        assertThatThrownBy(() -> service.move(1, 0, 2, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.move(6, 0, 3, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.move(4, 4, 4, 4, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.move(-1, 0, 0, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.getState().history()).isEmpty();
    }

    @Test
    void capturesAreTracked() {
        GameService service = new GameService();
        service.move(6, 4, 4, 4, null);
        service.move(1, 3, 3, 3, null);

        GameState state = service.move(4, 4, 3, 3, null);

        assertThat(state.capturedByWhite()).containsExactly(new PieceDto(Color.BLACK, PieceType.PAWN));
        assertThat(state.capturedByBlack()).isEmpty();
        assertThat(state.history().get(2).san()).isEqualTo("exd5");
    }

    @Test
    void promotionDefaultsToQueenAndAcceptsChoice() {
        GameService service = new GameService();
        service.move(6, 0, 4, 0, null);
        service.move(1, 0, 2, 0, null);
        service.move(4, 0, 3, 0, null);
        service.move(1, 1, 2, 1, null);
        service.move(3, 0, 2, 1, null);
        service.move(0, 1, 2, 2, null);
        service.move(2, 1, 1, 1, null);
        service.move(2, 2, 4, 3, null);

        GameState promoted = service.move(1, 1, 0, 0, PieceType.KNIGHT);

        assertThat(promoted.board().get(0).get(0)).isEqualTo(new PieceDto(Color.WHITE, PieceType.KNIGHT));
        assertThat(promoted.history().get(8).san()).isEqualTo("bxa8=N");
    }

    @Test
    void promotionRejectsKingAndPawn() {
        GameService service = new GameService();
        service.move(6, 0, 4, 0, null);
        service.move(1, 0, 2, 0, null);
        service.move(4, 0, 3, 0, null);
        service.move(1, 1, 2, 1, null);
        service.move(3, 0, 2, 1, null);
        service.move(0, 1, 2, 2, null);
        service.move(2, 1, 1, 1, null);
        service.move(2, 2, 4, 3, null);

        assertThatThrownBy(() -> service.move(1, 1, 0, 0, PieceType.KING))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.move(1, 1, 0, 0, PieceType.PAWN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void undoRestoresPreviousPosition() {
        GameService service = new GameService();
        service.move(6, 4, 4, 4, null);
        service.move(1, 3, 3, 3, null);
        service.move(4, 4, 3, 3, null);

        GameState state = service.undo();

        assertThat(state.history()).hasSize(2);
        assertThat(state.sideToMove()).isEqualTo(Color.WHITE);
        assertThat(state.board().get(4).get(4)).isEqualTo(new PieceDto(Color.WHITE, PieceType.PAWN));
        assertThat(state.board().get(3).get(3)).isEqualTo(new PieceDto(Color.BLACK, PieceType.PAWN));
        assertThat(state.capturedByWhite()).isEmpty();
        assertThat(state.lastMove().toRow()).isEqualTo(3);
    }

    @Test
    void undoWithoutMovesFails() {
        assertThatThrownBy(() -> new GameService().undo())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void newGameResetsEverything() {
        GameService service = new GameService();
        service.move(6, 4, 4, 4, null);
        service.move(1, 3, 3, 3, null);
        service.move(4, 4, 3, 3, null);

        GameState state = service.newGame();

        assertThat(state.history()).isEmpty();
        assertThat(state.capturedByWhite()).isEmpty();
        assertThat(state.sideToMove()).isEqualTo(Color.WHITE);
        assertThat(state.legalMoves()).hasSize(20);
        assertThat(state.lastMove()).isNull();
    }

    @Test
    void detectsCheckmate() {
        GameService service = new GameService();
        service.move(6, 4, 4, 4, null);
        service.move(1, 4, 3, 4, null);
        service.move(7, 3, 3, 7, null);
        service.move(0, 1, 2, 2, null);
        service.move(7, 5, 4, 2, null);
        service.move(0, 6, 2, 5, null);

        GameState state = service.move(3, 7, 1, 5, null);

        assertThat(state.checkmate()).isTrue();
        assertThat(state.gameOver()).isTrue();
        assertThat(state.result()).isEqualTo("WHITE_WINS");
        assertThat(state.history().get(6).san()).isEqualTo("Qxf7#");
    }
}
