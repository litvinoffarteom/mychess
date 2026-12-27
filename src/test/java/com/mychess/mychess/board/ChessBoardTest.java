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
        assertThat(board.getSideToMove()).isEqualTo(Color.BLACK);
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
    void movePieceRejectsWrongColorAndIllegalGeometry() {
        ChessBoard board = ChessBoard.initialPosition();

        assertThatThrownBy(() -> board.movePiece(1, 0, 2, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> board.movePiece(6, 0, 3, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> board.movePiece(7, 0, 5, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> board.movePiece(7, 1, 4, 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void knightJumpsOverPieces() {
        ChessBoard board = ChessBoard.initialPosition();

        assertThat(board.isLegalMove(7, 1, 5, 2)).isTrue();
        board.movePiece(7, 1, 5, 2);

        assertThat(board.getPiece(5, 2)).isEqualTo(new Piece(Color.WHITE, PieceType.KNIGHT));
        assertThat(board.getSideToMove()).isEqualTo(Color.BLACK);
    }

    @Test
    void slidingPiecesCannotJumpOverPieces() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 0, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(5, 0, new Piece(Color.WHITE, PieceType.PAWN));
        board.setPiece(4, 4, new Piece(Color.WHITE, PieceType.BISHOP));
        board.setPiece(6, 6, new Piece(Color.BLACK, PieceType.PAWN));

        assertThat(board.isLegalMove(7, 0, 4, 0)).isFalse();
        assertThat(board.isLegalMove(7, 0, 5, 0)).isFalse();
        assertThat(board.isLegalMove(4, 4, 6, 6)).isTrue();
        assertThat(board.isLegalMove(4, 4, 2, 2)).isTrue();
    }

    @Test
    void pawnMovesForwardOneOrTwoAndCapturesDiagonally() {
        ChessBoard board = ChessBoard.initialPosition();

        assertThat(board.isLegalMove(6, 4, 5, 4)).isTrue();
        assertThat(board.isLegalMove(6, 4, 4, 4)).isTrue();
        assertThat(board.isLegalMove(6, 4, 5, 3)).isFalse();

        board.movePiece(6, 4, 4, 4);
        board.movePiece(1, 3, 3, 3);
        board.movePiece(4, 4, 3, 3);

        assertThat(board.getPiece(3, 3)).isEqualTo(new Piece(Color.WHITE, PieceType.PAWN));
        assertThat(board.isEmpty(4, 4)).isTrue();
    }

    @Test
    void pawnCannotMoveTwoSquaresAfterMoving() {
        ChessBoard board = ChessBoard.initialPosition();
        board.movePiece(6, 0, 5, 0);
        board.movePiece(1, 0, 2, 0);

        assertThat(board.isLegalMove(5, 0, 3, 0)).isFalse();
    }

    @Test
    void pawnPromotesOnLastRank() {
        ChessBoard board = new ChessBoard();
        board.setPiece(1, 0, new Piece(Color.WHITE, PieceType.PAWN));
        board.setPiece(0, 7, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.KING));

        board.movePiece(1, 0, 0, 0, PieceType.KNIGHT);

        assertThat(board.getPiece(0, 0)).isEqualTo(new Piece(Color.WHITE, PieceType.KNIGHT));
        assertThatThrownBy(() -> board.movePiece(0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pawnPromotionRejectsInvalidPiece() {
        ChessBoard board = new ChessBoard();
        board.setPiece(1, 0, new Piece(Color.WHITE, PieceType.PAWN));
        board.setPiece(0, 7, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.KING));

        assertThatThrownBy(() -> board.movePiece(1, 0, 0, 0, PieceType.KING))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> board.movePiece(1, 0, 0, 0, PieceType.PAWN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(board.getPiece(1, 0)).isEqualTo(new Piece(Color.WHITE, PieceType.PAWN));
    }

    @Test
    void enPassantCapture() {
        ChessBoard board = new ChessBoard();
        board.setPiece(3, 4, new Piece(Color.WHITE, PieceType.PAWN));
        board.setPiece(1, 3, new Piece(Color.BLACK, PieceType.PAWN));
        board.setPiece(0, 7, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.KING));

        board.movePiece(7, 7, 7, 6);
        board.movePiece(1, 3, 3, 3);

        assertThat(board.isLegalMove(3, 4, 2, 3)).isTrue();
        Piece captured = board.movePiece(3, 4, 2, 3);

        assertThat(captured).isEqualTo(new Piece(Color.BLACK, PieceType.PAWN));
        assertThat(board.getPiece(2, 3)).isEqualTo(new Piece(Color.WHITE, PieceType.PAWN));
        assertThat(board.isEmpty(3, 3)).isTrue();
    }

    @Test
    void enPassantOnlyAvailableImmediately() {
        ChessBoard board = new ChessBoard();
        board.setPiece(3, 4, new Piece(Color.WHITE, PieceType.PAWN));
        board.setPiece(1, 3, new Piece(Color.BLACK, PieceType.PAWN));
        board.setPiece(0, 7, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.KING));

        board.movePiece(7, 7, 7, 6);
        board.movePiece(1, 3, 3, 3);
        board.movePiece(7, 6, 7, 7);
        board.movePiece(0, 7, 0, 6);

        assertThat(board.isLegalMove(3, 4, 2, 3)).isFalse();
    }

    @Test
    void castlingKingsideMovesRook() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(0, 0, new Piece(Color.BLACK, PieceType.ROOK));
        board.setCastlingRights(Color.WHITE, true, true);

        assertThat(board.isLegalMove(7, 4, 7, 6)).isTrue();
        board.movePiece(7, 4, 7, 6);

        assertThat(board.getPiece(7, 6)).isEqualTo(new Piece(Color.WHITE, PieceType.KING));
        assertThat(board.getPiece(7, 5)).isEqualTo(new Piece(Color.WHITE, PieceType.ROOK));
        assertThat(board.isEmpty(7, 4)).isTrue();
        assertThat(board.isEmpty(7, 7)).isTrue();
    }

    @Test
    void castlingQueensideMovesRook() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(7, 0, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.KING));
        board.setPiece(0, 7, new Piece(Color.BLACK, PieceType.ROOK));
        board.setCastlingRights(Color.WHITE, true, true);

        assertThat(board.isLegalMove(7, 4, 7, 2)).isTrue();
        board.movePiece(7, 4, 7, 2);

        assertThat(board.getPiece(7, 2)).isEqualTo(new Piece(Color.WHITE, PieceType.KING));
        assertThat(board.getPiece(7, 3)).isEqualTo(new Piece(Color.WHITE, PieceType.ROOK));
        assertThat(board.isEmpty(7, 0)).isTrue();
    }

    @Test
    void castlingBlockedByPiecesOrCheck() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(7, 5, new Piece(Color.WHITE, PieceType.KNIGHT));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.KING));
        board.setCastlingRights(Color.WHITE, true, true);

        assertThat(board.isLegalMove(7, 4, 7, 6)).isFalse();

        board.removePiece(7, 5);
        board.setPiece(0, 5, new Piece(Color.BLACK, PieceType.ROOK));
        assertThat(board.isLegalMove(7, 4, 7, 6)).isFalse();

        board.removePiece(0, 5);
        board.setPiece(0, 6, new Piece(Color.BLACK, PieceType.ROOK));
        assertThat(board.isLegalMove(7, 4, 7, 6)).isFalse();
    }

    @Test
    void castlingRightLostAfterKingOrRookMoves() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(7, 7, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.KING));
        board.setCastlingRights(Color.WHITE, true, true);

        board.movePiece(7, 7, 7, 6);
        board.movePiece(0, 4, 0, 3);
        board.movePiece(7, 6, 7, 7);
        board.movePiece(0, 3, 0, 4);

        assertThat(board.isLegalMove(7, 4, 7, 6)).isFalse();
    }

    @Test
    void kingCannotMoveIntoCheck() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.ROOK));
        board.setPiece(0, 0, new Piece(Color.BLACK, PieceType.KING));

        assertThat(board.isLegalMove(7, 4, 7, 3)).isTrue();
        assertThat(board.isLegalMove(7, 4, 6, 4)).isFalse();
        assertThat(board.isLegalMove(7, 4, 6, 3)).isTrue();
    }

    @Test
    void pinnedPieceCannotExposeKing() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(6, 4, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.ROOK));
        board.setPiece(0, 0, new Piece(Color.BLACK, PieceType.KING));

        assertThat(board.isLegalMove(6, 4, 6, 5)).isFalse();
        assertThat(board.isLegalMove(6, 4, 5, 4)).isTrue();
    }

    @Test
    void checkMustBeResolved() {
        ChessBoard board = new ChessBoard();
        board.setPiece(7, 4, new Piece(Color.WHITE, PieceType.KING));
        board.setPiece(6, 0, new Piece(Color.WHITE, PieceType.ROOK));
        board.setPiece(0, 4, new Piece(Color.BLACK, PieceType.ROOK));
        board.setPiece(0, 0, new Piece(Color.BLACK, PieceType.KING));

        assertThat(board.isInCheck()).isTrue();
        assertThat(board.isLegalMove(6, 0, 5, 0)).isFalse();
        assertThat(board.isLegalMove(6, 0, 6, 4)).isTrue();
        assertThat(board.isLegalMove(7, 4, 7, 3)).isTrue();
    }

    @Test
    void checkmateAndStalemateDetection() {
        ChessBoard checkmate = new ChessBoard();
        checkmate.setPiece(0, 0, new Piece(Color.BLACK, PieceType.KING));
        checkmate.setPiece(1, 1, new Piece(Color.WHITE, PieceType.QUEEN));
        checkmate.setPiece(2, 2, new Piece(Color.WHITE, PieceType.KING));
        checkmate.setSideToMove(Color.BLACK);

        assertThat(checkmate.isInCheck()).isTrue();
        assertThat(checkmate.isCheckmate()).isTrue();
        assertThat(checkmate.isStalemate()).isFalse();

        ChessBoard stalemate = new ChessBoard();
        stalemate.setPiece(0, 0, new Piece(Color.BLACK, PieceType.KING));
        stalemate.setPiece(1, 2, new Piece(Color.WHITE, PieceType.QUEEN));
        stalemate.setPiece(2, 1, new Piece(Color.WHITE, PieceType.KING));
        stalemate.setSideToMove(Color.BLACK);

        assertThat(stalemate.isInCheck()).isFalse();
        assertThat(stalemate.isStalemate()).isTrue();
        assertThat(stalemate.isCheckmate()).isFalse();
    }

    @Test
    void legalMovesListMatchesRules() {
        ChessBoard board = ChessBoard.initialPosition();

        assertThat(board.getLegalMoves(7, 1)).hasSize(2);
        assertThat(board.getLegalMoves(6, 4)).hasSize(2);
        assertThat(board.getLegalMoves(7, 0)).isEmpty();
        assertThat(board.getAllLegalMoves()).hasSize(20);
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
