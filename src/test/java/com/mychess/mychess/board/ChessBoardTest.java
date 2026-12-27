package com.mychess.mychess.board;

import com.mychess.mychess.piece.Color;
import com.mychess.mychess.piece.Piece;
import com.mychess.mychess.piece.PieceType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChessBoardTest {

    @Test
    void emptyBoardHasNoPieces() {
        ChessBoard board = new ChessBoard();

        for (int row = 0; row < ChessBoard.SIZE; row++) {
            for (int col = 0; col < ChessBoard.SIZE; col++) {
                assertThat(board.isEmpty(row, col)).isTrue();
            }
        }
    }

    @Test
    void initialPositionHasCorrectPieces() {
        ChessBoard board = ChessBoard.initialPosition();

        assertThat(board.getPiece(0, 0)).isEqualTo(new Piece(Color.BLACK, PieceType.ROOK));
        assertThat(board.getPiece(0, 4)).isEqualTo(new Piece(Color.BLACK, PieceType.KING));
        assertThat(board.getPiece(1, 3)).isEqualTo(new Piece(Color.BLACK, PieceType.PAWN));
        assertThat(board.getPiece(6, 3)).isEqualTo(new Piece(Color.WHITE, PieceType.PAWN));
        assertThat(board.getPiece(7, 0)).isEqualTo(new Piece(Color.WHITE, PieceType.ROOK));
        assertThat(board.getPiece(7, 4)).isEqualTo(new Piece(Color.WHITE, PieceType.KING));
        assertThat(board.getPiece(3, 3)).isNull();
        assertThat(board.getPieces(Color.WHITE)).hasSize(16);
        assertThat(board.getPieces(Color.BLACK)).hasSize(16);
    }

    @Test
    void setAndRemovePiece() {
        ChessBoard board = new ChessBoard();
        Piece queen = new Piece(Color.WHITE, PieceType.QUEEN);

        board.setPiece(4, 4, queen);
        assertThat(board.isOccupied(4, 4)).isTrue();
        assertThat(board.getPiece(4, 4)).isEqualTo(queen);

        assertThat(board.removePiece(4, 4)).isEqualTo(queen);
        assertThat(board.isEmpty(4, 4)).isTrue();
        assertThat(board.removePiece(4, 4)).isNull();
    }

    @Test
    void movePieceReturnsCapturedPiece() {
        ChessBoard board = new ChessBoard();
        Piece whiteRook = new Piece(Color.WHITE, PieceType.ROOK);
        Piece blackPawn = new Piece(Color.BLACK, PieceType.PAWN);
        board.setPiece(7, 0, whiteRook);
        board.setPiece(5, 0, blackPawn);

        Piece captured = board.movePiece(7, 0, 5, 0);

        assertThat(captured).isEqualTo(blackPawn);
        assertThat(board.getPiece(5, 0)).isEqualTo(whiteRook);
        assertThat(board.isEmpty(7, 0)).isTrue();
    }

    @Test
    void movePieceFromEmptySquareFails() {
        ChessBoard board = new ChessBoard();

        assertThatThrownBy(() -> board.movePiece(0, 0, 1, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void movePieceToSameSquareFails() {
        ChessBoard board = new ChessBoard();
        board.setPiece(0, 0, new Piece(Color.WHITE, PieceType.ROOK));

        assertThatThrownBy(() -> board.movePiece(0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void outOfBoundsAccessFails() {
        ChessBoard board = new ChessBoard();

        assertThatThrownBy(() -> board.getPiece(-1, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> board.setPiece(0, 8, new Piece(Color.WHITE, PieceType.PAWN)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> board.removePiece(8, 8))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void copyIsIndependent() {
        ChessBoard board = ChessBoard.initialPosition();
        ChessBoard copy = board.copy();

        assertThat(copy).isEqualTo(board);

        copy.movePiece(6, 4, 4, 4);
        assertThat(copy).isNotEqualTo(board);
        assertThat(board.getPiece(6, 4)).isEqualTo(new Piece(Color.WHITE, PieceType.PAWN));
    }

    @Test
    void clearRemovesAllPieces() {
        ChessBoard board = ChessBoard.initialPosition();

        board.clear();

        assertThat(board.getPieces(Color.WHITE)).isEmpty();
        assertThat(board.getPieces(Color.BLACK)).isEmpty();
    }

    @Test
    void toStringShowsInitialPosition() {
        String expected = """
                8 r n b q k b n r\s
                7 p p p p p p p p\s
                6 . . . . . . . .\s
                5 . . . . . . . .\s
                4 . . . . . . . .\s
                3 . . . . . . . .\s
                2 P P P P P P P P\s
                1 R N B Q K B N R\s
                  a b c d e f g h""";

        assertThat(ChessBoard.initialPosition().toString()).isEqualTo(expected);
    }
}
