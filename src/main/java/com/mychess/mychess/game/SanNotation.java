package com.mychess.mychess.game;

import com.mychess.mychess.board.ChessBoard;
import com.mychess.mychess.board.Move;
import com.mychess.mychess.piece.Piece;
import com.mychess.mychess.piece.PieceType;

import java.util.List;

/** Converts chess moves to Standard Algebraic Notation (SAN). */
public final class SanNotation {

    private SanNotation() {
    }

    /**
     * Returns the SAN representation of a move that has already been applied to {@code after}.
     *
     * @param before board position before the move
     * @param move   the move that was played
     * @param after  board position after the move
     */
    public static String toSan(ChessBoard before, Move move, ChessBoard after) {
        Piece moving = before.getPiece(move.fromRow(), move.fromCol());
        boolean capture = before.isOccupied(move.toRow(), move.toCol())
                || isEnPassant(before, move, moving);

        StringBuilder san = new StringBuilder();
        if (moving.pieceType() == PieceType.KING && Math.abs(move.toCol() - move.fromCol()) == 2) {
            san.append(move.toCol() > move.fromCol() ? "O-O" : "O-O-O");
        } else if (moving.pieceType() == PieceType.PAWN) {
            if (capture) {
                san.append(file(move.fromCol())).append('x');
            }
            san.append(square(move.toRow(), move.toCol()));
            if (move.promotion() != null) {
                san.append('=').append(pieceLetter(move.promotion()));
            }
        } else {
            san.append(pieceLetter(moving.pieceType()));
            san.append(disambiguation(before, move, moving));
            if (capture) {
                san.append('x');
            }
            san.append(square(move.toRow(), move.toCol()));
        }

        if (after.isCheckmate()) {
            san.append('#');
        } else if (after.isInCheck()) {
            san.append('+');
        }
        return san.toString();
    }

    private static boolean isEnPassant(ChessBoard before, Move move, Piece moving) {
        return moving.pieceType() == PieceType.PAWN
                && move.fromCol() != move.toCol()
                && before.isEmpty(move.toRow(), move.toCol());
    }

    private static String disambiguation(ChessBoard before, Move move, Piece moving) {
        List<Move> candidates = before.getAllLegalMoves().stream()
                .filter(m -> m.toRow() == move.toRow() && m.toCol() == move.toCol())
                .filter(m -> m.fromRow() != move.fromRow() || m.fromCol() != move.fromCol())
                .filter(m -> {
                    Piece other = before.getPiece(m.fromRow(), m.fromCol());
                    return other != null
                            && other.pieceType() == moving.pieceType()
                            && other.color() == moving.color();
                })
                .toList();
        if (candidates.isEmpty()) {
            return "";
        }
        boolean sameFile = candidates.stream().anyMatch(m -> m.fromCol() == move.fromCol());
        boolean sameRank = candidates.stream().anyMatch(m -> m.fromRow() == move.fromRow());
        if (!sameFile) {
            return String.valueOf(file(move.fromCol()));
        }
        if (!sameRank) {
            return String.valueOf(rank(move.fromRow()));
        }
        return square(move.fromRow(), move.fromCol());
    }

    private static char file(int col) {
        return (char) ('a' + col);
    }

    private static char rank(int row) {
        return (char) ('8' - row);
    }

    private static String square(int row, int col) {
        return "" + file(col) + rank(row);
    }

    private static String pieceLetter(PieceType type) {
        return switch (type) {
            case KING -> "K";
            case QUEEN -> "Q";
            case ROOK -> "R";
            case BISHOP -> "B";
            case KNIGHT -> "N";
            case PAWN -> "";
        };
    }
}
