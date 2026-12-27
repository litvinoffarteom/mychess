package com.mychess.mychess.multiplayer;

import com.mychess.mychess.piece.PieceType;

public record MultiplayerMoveRequest(Integer fromRow, Integer fromCol, Integer toRow, Integer toCol,
                                     PieceType promotion) {
}
