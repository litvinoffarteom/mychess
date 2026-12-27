package com.mychess.mychess.game;

import com.mychess.mychess.board.ChessBoard;
import com.mychess.mychess.board.Move;
import com.mychess.mychess.piece.Color;
import com.mychess.mychess.piece.Piece;
import com.mychess.mychess.piece.PieceType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SanNotationTest {

    @Test
    void pawnMoveAndCapture() {
        ChessBoard board = ChessBoard.initialPosition();
        assertThat(play(board, 6, 4, 4, 4, null)).isEqualTo("e4");
        assertThat(play(board, 1, 3, 3, 3, null)).isEqualTo("d5");
        assertThat(play(board, 4, 4, 3, 3, null)).isEqualTo("exd5");
    }

    @Test
    void pieceMoveWithDisambiguation() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(7, 1, new Piece(Color.WHITE, PieceType.KNIGHT));
        board.setPiece(7, 3, new Piece(Color.WHITE, PieceType.KNIGHT));

        assertThat(play(board, 7, 1, 5, 2, null)).isEqualTo("Nbc3");
        assertThat(play(board, 0, 4, 0, 3, null)).isEqualTo("Kd8");
        assertThat(play(board, 7, 3, 5, 4, null)).isEqualTo("Ne3");
        assertThat(play(board, 0, 3, 0, 4, null)).isEqualTo("Ke8");
        assertThat(play(board, 5, 2, 3, 3, null)).isEqualTo("Ncd5");
    }

    @Test
    void rankDisambiguation() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(7, 1, new Piece(Color.WHITE, PieceType.KNIGHT));
        board.setPiece(5, 1, new Piece(Color.WHITE, PieceType.KNIGHT));

        assertThat(play(board, 7, 1, 6, 3, null)).isEqualTo("N1d2");
    }

    @Test
    void castlingAndCheck() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.KING));
        board.setCastlingRights(Color.WHITE, true, true);

        assertThat(play(board, 7, 4, 7, 6, null)).isEqualTo("O-O");
    }

    @Test
    void promotionNotation() {
        ChessBoard board = new ChessBoard();
        board.setPiece(1, 0, new Piece(Color.WHITE, PieceType.PAWN));
        board.setPiece(0, 7, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.KING));

        assertThat(play(board, 1, 0, 0, 0, PieceType.QUEEN)).isEqualTo("a8=Q+");
    }

    private static String play(ChessBoard board, int fromRow, int fromCol, int toRow, int toCol,
                               PieceType promotion) {
        ChessBoard before = board.copy();
        Move move = new Move(fromRow, fromCol, toRow, toCol, promotion);
        board.movePiece(fromRow, fromCol, toRow, toCol, promotion);
        return SanNotation.toSan(before, move, board);
    }
}
