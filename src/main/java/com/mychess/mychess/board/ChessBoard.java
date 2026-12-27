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

    private Color sideToMove = Color.WHITE;
    private boolean whiteKingsideCastle;
    private boolean whiteQueensideCastle;
    private boolean blackKingsideCastle;
    private boolean blackQueensideCastle;
    private int[] enPassantTarget;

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
        whiteKingsideCastle = true;
        whiteQueensideCastle = true;
        blackKingsideCastle = true;
        blackQueensideCastle = true;
    }

    /** Removes all pieces from the board and resets the game state. */
    public void clear() {
        for (Piece[] row : squares) {
            Arrays.fill(row, null);
        }
        sideToMove = Color.WHITE;
        whiteKingsideCastle = false;
        whiteQueensideCastle = false;
        blackKingsideCastle = false;
        blackQueensideCastle = false;
        enPassantTarget = null;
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

    /** Returns the color whose turn it is to move. */
    public Color getSideToMove() {
        return sideToMove;
    }

    /** Sets the color whose turn it is to move. */
    public void setSideToMove(Color sideToMove) {
        this.sideToMove = Objects.requireNonNull(sideToMove, "sideToMove");
    }

    /** Sets the castling rights for the given color. */
    public void setCastlingRights(Color color, boolean kingside, boolean queenside) {
        Objects.requireNonNull(color, "color");
        if (color == Color.WHITE) {
            whiteKingsideCastle = kingside;
            whiteQueensideCastle = queenside;
        } else {
            blackKingsideCastle = kingside;
            blackQueensideCastle = queenside;
        }
    }

    /**
     * Returns {@code true} if the move from one square to another is legal for the side to move.
     * Does not modify the board.
     */
    public boolean isLegalMove(int fromRow, int fromCol, int toRow, int toCol) {
        if (!isInside(fromRow, fromCol) || !isInside(toRow, toCol)) {
            return false;
        }
        if (fromRow == toRow && fromCol == toCol) {
            return false;
        }
        Piece moving = squares[fromRow][fromCol];
        if (moving == null || moving.color() != sideToMove) {
            return false;
        }
        Piece target = squares[toRow][toCol];
        if (target != null && target.color() == moving.color()) {
            return false;
        }
        if (!isPseudoLegalMove(fromRow, fromCol, toRow, toCol, moving)) {
            return false;
        }
        return !leavesKingInCheck(fromRow, fromCol, toRow, toCol, moving);
    }

    /**
     * Returns all legal moves for the piece on the given square.
     *
     * @throws IllegalArgumentException if the square is out of bounds
     */
    public List<Move> getLegalMoves(int row, int col) {
        checkBounds(row, col);
        List<Move> moves = new ArrayList<>();
        Piece piece = squares[row][col];
        if (piece == null || piece.color() != sideToMove) {
            return moves;
        }
        for (int toRow = 0; toRow < SIZE; toRow++) {
            for (int toCol = 0; toCol < SIZE; toCol++) {
                if (isLegalMove(row, col, toRow, toCol)) {
                    moves.add(new Move(row, col, toRow, toCol, promotionFor(piece, toRow)));
                }
            }
        }
        return moves;
    }

    /** Returns all legal moves for the side to move. */
    public List<Move> getAllLegalMoves() {
        List<Move> moves = new ArrayList<>();
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                Piece piece = squares[row][col];
                if (piece != null && piece.color() == sideToMove) {
                    moves.addAll(getLegalMoves(row, col));
                }
            }
        }
        return moves;
    }

    /**
     * Moves the piece from one square to another, capturing any piece on the destination square.
     * The move must be legal for the side to move; a pawn reaching the last rank is promoted to a queen.
     *
     * @return the captured piece, or {@code null} if the destination square was empty
     * @throws IllegalArgumentException if a square is out of bounds, the source square is empty,
     *                                  the source and destination squares are the same,
     *                                  or the move is illegal
     */
    public Piece movePiece(int fromRow, int fromCol, int toRow, int toCol) {
        return movePiece(fromRow, fromCol, toRow, toCol, PieceType.QUEEN);
    }

    /**
     * Moves the piece from one square to another, promoting a pawn that reaches the last rank
     * to the given piece type.
     *
     * @return the captured piece, or {@code null} if the destination square was empty
     * @throws IllegalArgumentException if a square is out of bounds, the source square is empty,
     *                                  the source and destination squares are the same,
     *                                  the move is illegal, or the promotion piece is invalid
     */
    public Piece movePiece(int fromRow, int fromCol, int toRow, int toCol, PieceType promotion) {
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
        if (!isLegalMove(fromRow, fromCol, toRow, toCol)) {
            throw new IllegalArgumentException(
                    "Illegal move from (" + fromRow + ", " + fromCol + ") to (" + toRow + ", " + toCol + ")");
        }

        boolean enPassant = isEnPassantCapture(fromRow, fromCol, toRow, toCol, moving);
        boolean castling = moving.pieceType() == PieceType.KING && Math.abs(toCol - fromCol) == 2;
        boolean pawnDoublePush = moving.pieceType() == PieceType.PAWN && Math.abs(toRow - fromRow) == 2;
        boolean promotionMove = moving.pieceType() == PieceType.PAWN && (toRow == 0 || toRow == SIZE - 1);
        if (promotionMove && (promotion == null || promotion == PieceType.KING || promotion == PieceType.PAWN)) {
            throw new IllegalArgumentException("Invalid promotion piece: " + promotion);
        }

        Piece captured = enPassant
                ? squares[fromRow][toCol]
                : squares[toRow][toCol];

        if (enPassant) {
            squares[fromRow][toCol] = null;
        }
        squares[toRow][toCol] = moving;
        squares[fromRow][fromCol] = null;

        if (castling) {
            int rookFromCol = toCol > fromCol ? SIZE - 1 : 0;
            int rookToCol = toCol > fromCol ? toCol - 1 : toCol + 1;
            squares[toRow][rookToCol] = squares[fromRow][rookFromCol];
            squares[fromRow][rookFromCol] = null;
        }

        if (promotionMove) {
            squares[toRow][toCol] = new Piece(moving.color(), promotion);
        }

        updateCastlingRights(fromRow, fromCol, toRow, toCol);
        enPassantTarget = pawnDoublePush ? new int[]{(fromRow + toRow) / 2, fromCol} : null;
        sideToMove = sideToMove == Color.WHITE ? Color.BLACK : Color.WHITE;
        return captured;
    }

    /** Returns {@code true} if the given square is attacked by any piece of the given color. */
    public boolean isSquareAttacked(int row, int col, Color byColor) {
        checkBounds(row, col);
        Objects.requireNonNull(byColor, "byColor");

        int pawnDirection = byColor == Color.WHITE ? -1 : 1;
        for (int dc : new int[]{-1, 1}) {
            int pawnRow = row - pawnDirection;
            int pawnCol = col + dc;
            if (isInside(pawnRow, pawnCol)) {
                Piece piece = squares[pawnRow][pawnCol];
                if (piece != null && piece.color() == byColor && piece.pieceType() == PieceType.PAWN) {
                    return true;
                }
            }
        }

        int[][] knightOffsets = {{-2, -1}, {-2, 1}, {-1, -2}, {-1, 2}, {1, -2}, {1, 2}, {2, -1}, {2, 1}};
        for (int[] offset : knightOffsets) {
            int r = row + offset[0];
            int c = col + offset[1];
            if (isInside(r, c)) {
                Piece piece = squares[r][c];
                if (piece != null && piece.color() == byColor && piece.pieceType() == PieceType.KNIGHT) {
                    return true;
                }
            }
        }

        int[][] kingOffsets = {{-1, -1}, {-1, 0}, {-1, 1}, {0, -1}, {0, 1}, {1, -1}, {1, 0}, {1, 1}};
        for (int[] offset : kingOffsets) {
            int r = row + offset[0];
            int c = col + offset[1];
            if (isInside(r, c)) {
                Piece piece = squares[r][c];
                if (piece != null && piece.color() == byColor && piece.pieceType() == PieceType.KING) {
                    return true;
                }
            }
        }

        int[][] orthogonal = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] dir : orthogonal) {
            if (attackedAlongRay(row, col, dir[0], dir[1], byColor, PieceType.ROOK, PieceType.QUEEN)) {
                return true;
            }
        }

        int[][] diagonal = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
        for (int[] dir : diagonal) {
            if (attackedAlongRay(row, col, dir[0], dir[1], byColor, PieceType.BISHOP, PieceType.QUEEN)) {
                return true;
            }
        }
        return false;
    }

    /** Returns {@code true} if the king of the given color is in check. */
    public boolean isInCheck(Color color) {
        Objects.requireNonNull(color, "color");
        int[] king = findKing(color);
        return king != null && isSquareAttacked(king[0], king[1], opposite(color));
    }

    /** Returns {@code true} if the side to move is in check. */
    public boolean isInCheck() {
        return isInCheck(sideToMove);
    }

    /** Returns {@code true} if the side to move has no legal moves. */
    public boolean isCheckmate() {
        return isInCheck(sideToMove) && getAllLegalMoves().isEmpty();
    }

    /** Returns {@code true} if the side to move is not in check but has no legal moves. */
    public boolean isStalemate() {
        return !isInCheck(sideToMove) && getAllLegalMoves().isEmpty();
    }

    private boolean isPseudoLegalMove(int fromRow, int fromCol, int toRow, int toCol, Piece moving) {
        int rowDiff = toRow - fromRow;
        int colDiff = toCol - fromCol;
        int absRow = Math.abs(rowDiff);
        int absCol = Math.abs(colDiff);

        return switch (moving.pieceType()) {
            case PAWN -> isPseudoLegalPawnMove(fromRow, fromCol, toRow, toCol, moving);
            case KNIGHT -> (absRow == 2 && absCol == 1) || (absRow == 1 && absCol == 2);
            case BISHOP -> absRow == absCol && isPathClear(fromRow, fromCol, toRow, toCol);
            case ROOK -> (rowDiff == 0 || colDiff == 0) && isPathClear(fromRow, fromCol, toRow, toCol);
            case QUEEN -> (absRow == absCol || rowDiff == 0 || colDiff == 0)
                    && isPathClear(fromRow, fromCol, toRow, toCol);
            case KING -> isPseudoLegalKingMove(fromRow, fromCol, toRow, toCol, moving);
        };
    }

    private boolean isPseudoLegalPawnMove(int fromRow, int fromCol, int toRow, int toCol, Piece pawn) {
        int direction = pawn.color() == Color.WHITE ? -1 : 1;
        int startRow = pawn.color() == Color.WHITE ? 6 : 1;
        int rowDiff = toRow - fromRow;
        int colDiff = toCol - fromCol;
        Piece target = squares[toRow][toCol];

        if (colDiff == 0) {
            if (target != null) {
                return false;
            }
            if (rowDiff == direction) {
                return true;
            }
            return rowDiff == 2 * direction
                    && fromRow == startRow
                    && squares[fromRow + direction][fromCol] == null;
        }
        if (Math.abs(colDiff) == 1 && rowDiff == direction) {
            return target != null || isEnPassantCapture(fromRow, fromCol, toRow, toCol, pawn);
        }
        return false;
    }

    private boolean isPseudoLegalKingMove(int fromRow, int fromCol, int toRow, int toCol, Piece king) {
        int absRow = Math.abs(toRow - fromRow);
        int absCol = Math.abs(toCol - fromCol);
        if (absRow <= 1 && absCol <= 1) {
            return true;
        }
        if (absRow == 0 && absCol == 2) {
            return canCastle(fromRow, fromCol, toCol > fromCol, king);
        }
        return false;
    }

    private boolean canCastle(int row, int kingCol, boolean kingside, Piece king) {
        int homeRow = king.color() == Color.WHITE ? 7 : 0;
        if (row != homeRow || kingCol != 4) {
            return false;
        }
        if (kingside ? !hasKingsideCastleRight(king.color()) : !hasQueensideCastleRight(king.color())) {
            return false;
        }
        int rookCol = kingside ? SIZE - 1 : 0;
        Piece rook = squares[homeRow][rookCol];
        if (rook == null || rook.color() != king.color() || rook.pieceType() != PieceType.ROOK) {
            return false;
        }
        int step = kingside ? 1 : -1;
        int emptyEnd = kingside ? SIZE - 2 : 1;
        for (int col = kingCol + step; col != emptyEnd + step; col += step) {
            if (squares[homeRow][col] != null) {
                return false;
            }
        }
        Color opponent = opposite(king.color());
        int transitEnd = kingside ? kingCol + 2 : kingCol - 2;
        for (int col = kingCol; col != transitEnd + step; col += step) {
            if (isSquareAttacked(homeRow, col, opponent)) {
                return false;
            }
        }
        return true;
    }

    private boolean isEnPassantCapture(int fromRow, int fromCol, int toRow, int toCol, Piece pawn) {
        if (pawn.pieceType() != PieceType.PAWN || enPassantTarget == null) {
            return false;
        }
        int direction = pawn.color() == Color.WHITE ? -1 : 1;
        if (toRow != enPassantTarget[0] || toCol != enPassantTarget[1]) {
            return false;
        }
        if (toRow - fromRow != direction || Math.abs(toCol - fromCol) != 1) {
            return false;
        }
        Piece victim = squares[fromRow][toCol];
        return victim != null && victim.color() == opposite(pawn.color()) && victim.pieceType() == PieceType.PAWN;
    }

    private boolean leavesKingInCheck(int fromRow, int fromCol, int toRow, int toCol, Piece moving) {
        boolean enPassant = isEnPassantCapture(fromRow, fromCol, toRow, toCol, moving);
        boolean castling = moving.pieceType() == PieceType.KING && Math.abs(toCol - fromCol) == 2;

        Piece targetPiece = squares[toRow][toCol];
        Piece enPassantVictim = enPassant ? squares[fromRow][toCol] : null;
        if (enPassant) {
            squares[fromRow][toCol] = null;
        }
        squares[toRow][toCol] = moving;
        squares[fromRow][fromCol] = null;

        int rookFromCol = -1;
        int rookToCol = -1;
        Piece rook = null;
        if (castling) {
            rookFromCol = toCol > fromCol ? SIZE - 1 : 0;
            rookToCol = toCol > fromCol ? toCol - 1 : toCol + 1;
            rook = squares[fromRow][rookFromCol];
            squares[fromRow][rookToCol] = rook;
            squares[fromRow][rookFromCol] = null;
        }

        boolean inCheck = isInCheck(moving.color());

        if (castling) {
            squares[fromRow][rookFromCol] = rook;
            squares[fromRow][rookToCol] = null;
        }
        squares[fromRow][fromCol] = moving;
        squares[toRow][toCol] = targetPiece;
        if (enPassant) {
            squares[fromRow][toCol] = enPassantVictim;
        }
        return inCheck;
    }

    private boolean attackedAlongRay(int row, int col, int dRow, int dCol, Color byColor,
                                     PieceType slider, PieceType queen) {
        int r = row + dRow;
        int c = col + dCol;
        while (isInside(r, c)) {
            Piece piece = squares[r][c];
            if (piece != null) {
                return piece.color() == byColor
                        && (piece.pieceType() == slider || piece.pieceType() == queen);
            }
            r += dRow;
            c += dCol;
        }
        return false;
    }

    private boolean isPathClear(int fromRow, int fromCol, int toRow, int toCol) {
        int stepRow = Integer.signum(toRow - fromRow);
        int stepCol = Integer.signum(toCol - fromCol);
        int r = fromRow + stepRow;
        int c = fromCol + stepCol;
        while (r != toRow || c != toCol) {
            if (squares[r][c] != null) {
                return false;
            }
            r += stepRow;
            c += stepCol;
        }
        return true;
    }

    private int[] findKing(Color color) {
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                Piece piece = squares[row][col];
                if (piece != null && piece.color() == color && piece.pieceType() == PieceType.KING) {
                    return new int[]{row, col};
                }
            }
        }
        return null;
    }

    private void updateCastlingRights(int fromRow, int fromCol, int toRow, int toCol) {
        Piece moved = squares[toRow][toCol];
        if (moved != null && moved.pieceType() == PieceType.KING) {
            if (moved.color() == Color.WHITE) {
                whiteKingsideCastle = false;
                whiteQueensideCastle = false;
            } else {
                blackKingsideCastle = false;
                blackQueensideCastle = false;
            }
        }
        revokeCastlingRightForSquare(fromRow, fromCol);
        revokeCastlingRightForSquare(toRow, toCol);
    }

    private void revokeCastlingRightForSquare(int row, int col) {
        if (row == 7 && col == 0) {
            whiteQueensideCastle = false;
        } else if (row == 7 && col == 7) {
            whiteKingsideCastle = false;
        } else if (row == 0 && col == 0) {
            blackQueensideCastle = false;
        } else if (row == 0 && col == 7) {
            blackKingsideCastle = false;
        }
    }

    private boolean hasKingsideCastleRight(Color color) {
        return color == Color.WHITE ? whiteKingsideCastle : blackKingsideCastle;
    }

    private boolean hasQueensideCastleRight(Color color) {
        return color == Color.WHITE ? whiteQueensideCastle : blackQueensideCastle;
    }

    private static Color opposite(Color color) {
        return color == Color.WHITE ? Color.BLACK : Color.WHITE;
    }

    private static PieceType promotionFor(Piece piece, int toRow) {
        if (piece.pieceType() == PieceType.PAWN && (toRow == 0 || toRow == SIZE - 1)) {
            return PieceType.QUEEN;
        }
        return null;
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
        copy.sideToMove = sideToMove;
        copy.whiteKingsideCastle = whiteKingsideCastle;
        copy.whiteQueensideCastle = whiteQueensideCastle;
        copy.blackKingsideCastle = blackKingsideCastle;
        copy.blackQueensideCastle = blackQueensideCastle;
        copy.enPassantTarget = enPassantTarget == null ? null : enPassantTarget.clone();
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
