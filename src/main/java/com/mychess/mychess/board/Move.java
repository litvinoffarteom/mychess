package com.mychess.mychess.board;

import com.mychess.mychess.piece.PieceType;

/**
 * A legal move from one square to another.
 *
 * @param promotion piece type a pawn is promoted to, or {@code null} if the move is not a promotion
 */
public record Move(int fromRow, int fromCol, int toRow, int toCol, PieceType promotion) {
}
