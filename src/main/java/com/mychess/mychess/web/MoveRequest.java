package com.mychess.mychess.web;

import com.mychess.mychess.piece.PieceType;

/** Request body for making a move. */
public record MoveRequest(Integer fromRow, Integer fromCol, Integer toRow, Integer toCol, PieceType promotion) {
}
