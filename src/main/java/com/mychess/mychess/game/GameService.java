package com.mychess.mychess.game;

import com.mychess.mychess.board.ChessBoard;
import com.mychess.mychess.board.Move;
import com.mychess.mychess.piece.Color;
import com.mychess.mychess.piece.Piece;
import com.mychess.mychess.piece.PieceType;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Holds the state of a single chess game for one user session. */
@Service
@SessionScope
public class GameService {

    private ChessBoard board = ChessBoard.initialPosition();
    private final List<MoveRecord> history = new ArrayList<>();
    private final List<Piece> capturedByWhite = new ArrayList<>();
    private final List<Piece> capturedByBlack = new ArrayList<>();
    private final Deque<Snapshot> undoStack = new ArrayDeque<>();
    private Move lastMove;

    public synchronized GameState getState() {
        List<List<PieceDto>> squares = new ArrayList<>(ChessBoard.SIZE);
        for (int row = 0; row < ChessBoard.SIZE; row++) {
            List<PieceDto> line = new ArrayList<>(ChessBoard.SIZE);
            for (int col = 0; col < ChessBoard.SIZE; col++) {
                line.add(PieceDto.from(board.getPiece(row, col)));
            }
            squares.add(line);
        }

        boolean checkmate = board.isCheckmate();
        boolean stalemate = board.isStalemate();
        String result = null;
        if (checkmate) {
            result = board.getSideToMove() == Color.WHITE ? "BLACK_WINS" : "WHITE_WINS";
        } else if (stalemate) {
            result = "DRAW";
        }

        return new GameState(
                squares,
                board.getSideToMove(),
                board.isInCheck(),
                checkmate,
                stalemate,
                checkmate || stalemate,
                result,
                List.copyOf(board.getAllLegalMoves()),
                lastMove,
                List.copyOf(history),
                capturedByWhite.stream().map(PieceDto::from).toList(),
                capturedByBlack.stream().map(PieceDto::from).toList()
        );
    }

    public synchronized GameState move(int fromRow, int fromCol, int toRow, int toCol, PieceType promotion) {
        if (!ChessBoard.isInside(fromRow, fromCol) || !ChessBoard.isInside(toRow, toCol)) {
            throw new IllegalArgumentException("Square is outside the board");
        }
        if (fromRow == toRow && fromCol == toCol) {
            throw new IllegalArgumentException("Source and destination squares must differ");
        }
        Piece moving = board.getPiece(fromRow, fromCol);
        if (moving == null) {
            throw new IllegalArgumentException("There is no piece on the selected square");
        }
        if (moving.color() != board.getSideToMove()) {
            throw new IllegalArgumentException("It is not this piece's turn to move");
        }
        if (!board.isLegalMove(fromRow, fromCol, toRow, toCol)) {
            throw new IllegalArgumentException("Illegal move");
        }

        PieceType effectivePromotion = null;
        if (moving.pieceType() == PieceType.PAWN && (toRow == 0 || toRow == ChessBoard.SIZE - 1)) {
            effectivePromotion = promotion == null ? PieceType.QUEEN : promotion;
            if (effectivePromotion == PieceType.KING || effectivePromotion == PieceType.PAWN) {
                throw new IllegalArgumentException(
                        "A pawn can only be promoted to a queen, rook, bishop or knight");
            }
        }

        ChessBoard before = board.copy();
        Move move = new Move(fromRow, fromCol, toRow, toCol, effectivePromotion);
        undoStack.push(new Snapshot(board.copy(), history.size(),
                capturedByWhite.size(), capturedByBlack.size(), lastMove));

        Piece captured = board.movePiece(fromRow, fromCol, toRow, toCol, effectivePromotion);
        if (captured != null) {
            if (captured.color() == Color.BLACK) {
                capturedByWhite.add(captured);
            } else {
                capturedByBlack.add(captured);
            }
        }
        history.add(new MoveRecord(move, SanNotation.toSan(before, move, board)));
        lastMove = move;
        return getState();
    }

    public synchronized GameState newGame() {
        board = ChessBoard.initialPosition();
        history.clear();
        capturedByWhite.clear();
        capturedByBlack.clear();
        undoStack.clear();
        lastMove = null;
        return getState();
    }

    public synchronized GameState undo() {
        if (undoStack.isEmpty()) {
            throw new IllegalArgumentException("There are no moves to undo");
        }
        Snapshot snapshot = undoStack.pop();
        board = snapshot.board();
        truncate(history, snapshot.historySize());
        truncate(capturedByWhite, snapshot.capturedByWhiteSize());
        truncate(capturedByBlack, snapshot.capturedByBlackSize());
        lastMove = snapshot.lastMove();
        return getState();
    }

    private static <T> void truncate(List<T> list, int size) {
        while (list.size() > size) {
            list.remove(list.size() - 1);
        }
    }

    private record Snapshot(ChessBoard board, int historySize, int capturedByWhiteSize,
                            int capturedByBlackSize, Move lastMove) {
    }
}
