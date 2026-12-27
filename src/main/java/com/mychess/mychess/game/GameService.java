package com.mychess.mychess.game;

import com.mychess.mychess.piece.PieceType;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;

/** Holds the state of a single local chess game for one user session. */
@Service
@SessionScope
public class GameService {

    private final ChessGame game = new ChessGame();

    public synchronized GameState getState() {
        return game.getState();
    }

    public synchronized GameState move(int fromRow, int fromCol, int toRow, int toCol, PieceType promotion) {
        return game.move(fromRow, fromCol, toRow, toCol, promotion);
    }

    public synchronized GameState newGame() {
        return game.reset();
    }

    public synchronized GameState undo() {
        return game.undo();
    }
}
