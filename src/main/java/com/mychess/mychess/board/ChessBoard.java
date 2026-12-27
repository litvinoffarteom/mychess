package com.mychess.mychess.board;

import com.mychess.mychess.piece.Color;
import com.mychess.mychess.piece.Piece;
import com.mychess.mychess.piece.PieceType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Represents an 8x8 chess board.
 *
 * <p>Rows are numbered from 0 (rank 8, black's back rank) to 7 (rank 1, white's back rank).
 * Columns are numbered from 0 (file 'a') to 7 (file 'h').
 */
public class ChessBoard {

    public static final int SIZE = 8;

    private static final PieceType[] BACK_RANK = {
            PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
            PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
    };

    private final Piece[][] squares;

    /** Creates an empty board. */
    public ChessBoard() {
        this.squares = new Piece[SIZE][SIZE];
    }

    /** Creates a board with pieces in the standard starting position. */
    public static ChessBoard initialPosition() {
        ChessBoard board = new ChessBoard();
        board.setupInitialPosition();
        return board;
    }

    /** Places all pieces in the standard starting position, clearing the board first. */
    public void setupInitialPosition() {
        clear();
        for (int col = 0; col < SIZE; col++) {
            squares[0][col] = new Piece(Color.BLACK, BACK_RANK[col]);
            squares[1][col] = new Piece(Color.BLACK, PieceType.PAWN);
            squares[6][col] = new Piece(Color.WHITE, PieceType.PAWN);
            squares[7][col] = new Piece(Color.WHITE, BACK_RANK[col]);
        }
    }

    /** Removes all pieces from the board. */
    public void clear() {
        for (Piece[] row : squares) {
            Arrays.fill(row, null);
        }
    }

    /**
     * Returns the piece on the given square, or {@code null} if the square is empty.
     *
     * @throws IllegalArgumentException if the square is out of bounds
     */
    public Piece getPiece(int row, int col) {
        checkBounds(row, col);
        return squares[row][col];
    }

    /**
     * Places a piece on the given square, replacing any piece that was there.
     *
     * @throws IllegalArgumentException if the square is out of bounds
     */
    public void setPiece(int row, int col, Piece piece) {
        checkBounds(row, col);
        squares[row][col] = piece;
    }

    /**
     * Removes and returns the piece on the given square.
     *
     * @return the removed piece, or {@code null} if the square was empty
     * @throws IllegalArgumentException if the square is out of bounds
     */
    public Piece removePiece(int row, int col) {
        checkBounds(row, col);
        Piece removed = squares[row][col];
        squares[row][col] = null;
        return removed;
    }

    public boolean isEmpty(int row, int col) {
        return getPiece(row, col) == null;
    }

    public boolean isOccupied(int row, int col) {
        return !isEmpty(row, col);
    }

    /**
     * Moves the piece from one square to another, capturing any piece on the destination square.
     *
     * @return the captured piece, or {@code null} if the destination square was empty
     * @throws IllegalArgumentException if a square is out of bounds, the source square is empty,
     *                                  or the source and destination squares are the same
     */
    public Piece movePiece(int fromRow, int fromCol, int toRow, int toCol) {
        checkBounds(fromRow, fromCol);
        checkBounds(toRow, toCol);
        if (fromRow == toRow && fromCol == toCol) {
            throw new IllegalArgumentException("Source and destination squares must differ");
        }
        Piece moving = squares[fromRow][fromCol];
        if (moving == null) {
            throw new IllegalArgumentException(
                    "No piece at source square (" + fromRow + ", " + fromCol + ")");
        }
        Piece captured = squares[toRow][toCol];
        squares[toRow][toCol] = moving;
        squares[fromRow][fromCol] = null;
        return captured;
    }

    /** Returns all pieces of the given color currently on the board. */
    public List<Piece> getPieces(Color color) {
        Objects.requireNonNull(color, "color");
        List<Piece> pieces = new ArrayList<>();
        for (Piece[] row : squares) {
            for (Piece piece : row) {
                if (piece != null && piece.color() == color) {
                    pieces.add(piece);
                }
            }
        }
        return pieces;
    }

    /** Returns an independent copy of this board. */
    public ChessBoard copy() {
        ChessBoard copy = new ChessBoard();
        for (int row = 0; row < SIZE; row++) {
            System.arraycopy(squares[row], 0, copy.squares[row], 0, SIZE);
        }
        return copy;
    }

    /** Returns {@code true} if the given coordinates are within the board. */
    public static boolean isInside(int row, int col) {
        return row >= 0 && row < SIZE && col >= 0 && col < SIZE;
    }

    private static void checkBounds(int row, int col) {
        if (!isInside(row, col)) {
            throw new IllegalArgumentException("Square out of bounds: (" + row + ", " + col + ")");
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ChessBoard other)) {
            return false;
        }
        return Arrays.deepEquals(squares, other.squares);
    }

    @Override
    public int hashCode() {
        return Arrays.deepHashCode(squares);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int row = 0; row < SIZE; row++) {
            sb.append(SIZE - row).append(' ');
            for (int col = 0; col < SIZE; col++) {
                Piece piece = squares[row][col];
                sb.append(piece == null ? '.' : pieceSymbol(piece)).append(' ');
            }
            sb.append('\n');
        }
        sb.append("  a b c d e f g h");
        return sb.toString();
    }

    private static char pieceSymbol(Piece piece) {
        char symbol = switch (piece.pieceType()) {
            case KING -> 'K';
            case QUEEN -> 'Q';
            case BISHOP -> 'B';
            case KNIGHT -> 'N';
            case ROOK -> 'R';
            case PAWN -> 'P';
        };
        return piece.color() == Color.WHITE ? symbol : Character.toLowerCase(symbol);
    }
}
