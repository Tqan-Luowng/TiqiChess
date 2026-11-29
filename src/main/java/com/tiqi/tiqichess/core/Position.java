package com.tiqi.tiqichess.core;

import java.util.Arrays;

/**
 * Trạng thái bàn cờ 8x8 (mảng 64 ô) cùng quyền nhập thành, ô bắt tốt qua đường,
 * bộ đếm luật 50 nước, số nước đầy đủ, khóa băm Zobrist và ngăn xếp hoàn tác {@code UndoState}.
 */
public final class Position {
    public static final int CASTLE_WHITE_KING = 1;   // K
    public static final int CASTLE_WHITE_QUEEN = 2;  // Q
    public static final int CASTLE_BLACK_KING = 4;   // k
    public static final int CASTLE_BLACK_QUEEN = 8;  // q
    public static final int CASTLE_ALL = 15;

    /**
     * Mặt nạ giữ quyền nhập thành cho từng ô: khi bất kỳ quân nào đi từ {@code from}
     * hoặc đi vào/ăn quân tại {@code to} (kể cả ăn Xe ở góc), quyền nhập thành tương ứng tự động bị xóa.
     */
    private static final int[] CASTLING_MASK = new int[64];

    private static final int[][] KNIGHT_DELTAS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
            {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };
    private static final int[][] KING_DELTAS = {
            {-1, -1}, {0, -1}, {1, -1},
            {-1, 0},           {1, 0},
            {-1, 1},  {0, 1},  {1, 1}
    };
    private static final int[][] ORTHOGONAL_DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAGONAL_DIRS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    static {
        Arrays.fill(CASTLING_MASK, CASTLE_ALL);
        CASTLING_MASK[Square.A1.index()] &= ~CASTLE_WHITE_QUEEN;
        CASTLING_MASK[Square.H1.index()] &= ~CASTLE_WHITE_KING;
        CASTLING_MASK[Square.E1.index()] &= ~(CASTLE_WHITE_KING | CASTLE_WHITE_QUEEN);
        CASTLING_MASK[Square.A8.index()] &= ~CASTLE_BLACK_QUEEN;
        CASTLING_MASK[Square.H8.index()] &= ~CASTLE_BLACK_KING;
        CASTLING_MASK[Square.E8.index()] &= ~(CASTLE_BLACK_KING | CASTLE_BLACK_QUEEN);
    }

    private static final class UndoState {
        Piece movingPiece;
        Piece capturedPiece;
        int capturedSquare;
        int castlingRights;
        int enPassantSq;
        int halfmoveClock;
        long zobristKey;
    }

    private final Piece[] board = new Piece[64];
    private int whiteKingSq = -1;
    private int blackKingSq = -1;
    private Color sideToMove = Color.WHITE;
    private int castlingRights = 0;
    private int enPassantSq = -1;
    private int halfmoveClock = 0;
    private int fullmoveNumber = 1;
    private long zobristKey = 0L;

    private UndoState[] undoStack = new UndoState[128];
    private int undoDepth = 0;

    public Position() {
        for (int i = 0; i < undoStack.length; i++) {
            undoStack[i] = new UndoState();
        }
    }

    public static Position initial() {
        return Fen.parse(Fen.START_FEN);
    }

    public Position copy() {
        Position copy = new Position();
        System.arraycopy(this.board, 0, copy.board, 0, 64);
        copy.whiteKingSq = this.whiteKingSq;
        copy.blackKingSq = this.blackKingSq;
        copy.sideToMove = this.sideToMove;
        copy.castlingRights = this.castlingRights;
        copy.enPassantSq = this.enPassantSq;
        copy.halfmoveClock = this.halfmoveClock;
        copy.fullmoveNumber = this.fullmoveNumber;
        copy.zobristKey = this.zobristKey;
        return copy;
    }

    public Piece getPiece(int squareIndex) {
        return board[squareIndex];
    }

    public Piece getPiece(Square square) {
        return board[square.index()];
    }

    public void setPiece(int squareIndex, Piece piece) {
        board[squareIndex] = piece;
        if (piece == Piece.WHITE_KING) {
            whiteKingSq = squareIndex;
        } else if (piece == Piece.BLACK_KING) {
            blackKingSq = squareIndex;
        }
    }

    public Color getSideToMove() {
        return sideToMove;
    }

    public void setSideToMove(Color sideToMove) {
        this.sideToMove = sideToMove;
    }

    public int getCastlingRights() {
        return castlingRights;
    }

    public void setCastlingRights(int castlingRights) {
        this.castlingRights = castlingRights & CASTLE_ALL;
    }

    public boolean canCastle(int flagBit) {
        return (castlingRights & flagBit) != 0;
    }

    public int getEnPassantSq() {
        return enPassantSq;
    }

    public Square getEnPassantSquare() {
        return enPassantSq >= 0 ? Square.of(enPassantSq) : null;
    }

    public void setEnPassantSq(int enPassantSq) {
        this.enPassantSq = enPassantSq;
    }

    public int getHalfmoveClock() {
        return halfmoveClock;
    }

    public void setHalfmoveClock(int halfmoveClock) {
        this.halfmoveClock = halfmoveClock;
    }

    public int getFullmoveNumber() {
        return fullmoveNumber;
    }

    public void setFullmoveNumber(int fullmoveNumber) {
        this.fullmoveNumber = fullmoveNumber;
    }

    public int getKingSquareIndex(Color color) {
        return color == Color.WHITE ? whiteKingSq : blackKingSq;
    }

    public Square getKingSquare(Color color) {
        int sq = getKingSquareIndex(color);
        return sq >= 0 ? Square.of(sq) : null;
    }

    public long getZobristKey() {
        return zobristKey;
    }

    public void refreshZobristKey() {
        this.zobristKey = computeZobristKey();
    }

    public long computeZobristKey() {
        long key = 0L;
        for (int sq = 0; sq < 64; sq++) {
            Piece p = board[sq];
            if (p != null) {
                key ^= Zobrist.pieceSquare(p, sq);
            }
        }
        if (sideToMove == Color.BLACK) {
            key ^= Zobrist.blackToMove();
        }
        key ^= Zobrist.castling(castlingRights);
        if (enPassantSq != -1) {
            key ^= Zobrist.enPassantFile(enPassantSq & 7);
        }
        return key;
    }

    /**
     * Thực thi một nước đi trên bàn cờ và đẩy trạng thái cũ vào ngăn xếp hoàn tác.
     */
    public void makeMove(Move move) {
        if (undoDepth >= undoStack.length) {
            int oldLen = undoStack.length;
            undoStack = Arrays.copyOf(undoStack, oldLen * 2);
            for (int i = oldLen; i < undoStack.length; i++) {
                undoStack[i] = new UndoState();
            }
        }

        int from = move.from().index();
        int to = move.to().index();
        Piece movingPiece = board[from];
        Color mover = sideToMove;

        int capturedSq;
        Piece capturedPiece;
        if (move.flag() == MoveFlag.EN_PASSANT) {
            capturedSq = move.from().rank() * 8 + move.to().file();
            capturedPiece = board[capturedSq];
        } else {
            capturedSq = to;
            capturedPiece = board[to];
        }

        UndoState undo = undoStack[undoDepth++];
        undo.movingPiece = movingPiece;
        undo.capturedPiece = capturedPiece;
        undo.capturedSquare = capturedSq;
        undo.castlingRights = this.castlingRights;
        undo.enPassantSq = this.enPassantSq;
        undo.halfmoveClock = this.halfmoveClock;
        undo.zobristKey = this.zobristKey;

        long key = this.zobristKey;
        if (this.enPassantSq != -1) {
            key ^= Zobrist.enPassantFile(this.enPassantSq & 7);
        }
        key ^= Zobrist.castling(this.castlingRights);
        key ^= Zobrist.pieceSquare(movingPiece, from);

        if (capturedPiece != null) {
            board[capturedSq] = null;
            key ^= Zobrist.pieceSquare(capturedPiece, capturedSq);
        }

        board[from] = null;
        Piece placedPiece = move.isPromotion() ? Piece.of(mover, move.promotion()) : movingPiece;
        board[to] = placedPiece;
        key ^= Zobrist.pieceSquare(placedPiece, to);

        if (movingPiece.getType() == PieceType.KING) {
            if (mover == Color.WHITE) {
                whiteKingSq = to;
            } else {
                blackKingSq = to;
            }
            if (move.flag() == MoveFlag.CASTLE_KING_SIDE) {
                if (mover == Color.WHITE) {
                    board[5] = board[7];
                    board[7] = null;
                    key ^= Zobrist.pieceSquare(Piece.WHITE_ROOK, 7) ^ Zobrist.pieceSquare(Piece.WHITE_ROOK, 5);
                } else {
                    board[61] = board[63];
                    board[63] = null;
                    key ^= Zobrist.pieceSquare(Piece.BLACK_ROOK, 63) ^ Zobrist.pieceSquare(Piece.BLACK_ROOK, 61);
                }
            } else if (move.flag() == MoveFlag.CASTLE_QUEEN_SIDE) {
                if (mover == Color.WHITE) {
                    board[3] = board[0];
                    board[0] = null;
                    key ^= Zobrist.pieceSquare(Piece.WHITE_ROOK, 0) ^ Zobrist.pieceSquare(Piece.WHITE_ROOK, 3);
                } else {
                    board[59] = board[56];
                    board[56] = null;
                    key ^= Zobrist.pieceSquare(Piece.BLACK_ROOK, 56) ^ Zobrist.pieceSquare(Piece.BLACK_ROOK, 59);
                }
            }
        }

        this.castlingRights &= CASTLING_MASK[from] & CASTLING_MASK[to];
        key ^= Zobrist.castling(this.castlingRights);

        if (move.flag() == MoveFlag.DOUBLE_PAWN_PUSH) {
            this.enPassantSq = (from + to) >>> 1;
            key ^= Zobrist.enPassantFile(this.enPassantSq & 7);
        } else {
            this.enPassantSq = -1;
        }

        if (movingPiece.getType() == PieceType.PAWN || capturedPiece != null) {
            this.halfmoveClock = 0;
        } else {
            this.halfmoveClock++;
        }

        if (mover == Color.BLACK) {
            this.fullmoveNumber++;
        }

        this.sideToMove = mover.opposite();
        key ^= Zobrist.blackToMove();
        this.zobristKey = key;
    }

    /**
     * Hoàn tác nước đi gần nhất, khôi phục chính xác 100% trạng thái bàn cờ và khóa Zobrist.
     */
    public void unmakeMove(Move move) {
        UndoState undo = undoStack[--undoDepth];
        Color mover = sideToMove.opposite();
        int from = move.from().index();
        int to = move.to().index();

        this.sideToMove = mover;
        if (mover == Color.BLACK) {
            this.fullmoveNumber--;
        }
        this.castlingRights = undo.castlingRights;
        this.enPassantSq = undo.enPassantSq;
        this.halfmoveClock = undo.halfmoveClock;
        this.zobristKey = undo.zobristKey;

        board[to] = null;
        board[from] = undo.movingPiece;

        if (undo.capturedPiece != null) {
            board[undo.capturedSquare] = undo.capturedPiece;
        }

        if (undo.movingPiece.getType() == PieceType.KING) {
            if (mover == Color.WHITE) {
                whiteKingSq = from;
            } else {
                blackKingSq = from;
            }
            if (move.flag() == MoveFlag.CASTLE_KING_SIDE) {
                if (mover == Color.WHITE) {
                    board[7] = board[5];
                    board[5] = null;
                } else {
                    board[63] = board[61];
                    board[61] = null;
                }
            } else if (move.flag() == MoveFlag.CASTLE_QUEEN_SIDE) {
                if (mover == Color.WHITE) {
                    board[0] = board[3];
                    board[3] = null;
                } else {
                    board[56] = board[59];
                    board[59] = null;
                }
            }
        }
    }

    /**
     * Kiểm tra ô {@code targetSq} có đang bị bất kỳ quân nào của bên {@code attackerColor} khống chế hay không.
     */
    public boolean isSquareAttacked(int targetSq, Color attackerColor) {
        int tf = targetSq & 7;
        int tr = targetSq >>> 3;

        // 1. Tốt tấn công chéo
        int pawnSourceRank = attackerColor == Color.WHITE ? tr - 1 : tr + 1;
        if (pawnSourceRank >= 0 && pawnSourceRank < 8) {
            Piece attackerPawn = Piece.of(attackerColor, PieceType.PAWN);
            if (tf > 0 && board[pawnSourceRank * 8 + (tf - 1)] == attackerPawn) {
                return true;
            }
            if (tf < 7 && board[pawnSourceRank * 8 + (tf + 1)] == attackerPawn) {
                return true;
            }
        }

        // 2. Mã nhảy chữ L
        Piece attackerKnight = Piece.of(attackerColor, PieceType.KNIGHT);
        for (int[] d : KNIGHT_DELTAS) {
            int nf = tf + d[0];
            int nr = tr + d[1];
            if (nf >= 0 && nf < 8 && nr >= 0 && nr < 8 && board[nr * 8 + nf] == attackerKnight) {
                return true;
            }
        }

        // 3. Vua đứng kề 8 hướng
        Piece attackerKing = Piece.of(attackerColor, PieceType.KING);
        for (int[] d : KING_DELTAS) {
            int kf = tf + d[0];
            int kr = tr + d[1];
            if (kf >= 0 && kf < 8 && kr >= 0 && kr < 8 && board[kr * 8 + kf] == attackerKing) {
                return true;
            }
        }

        // 4. Tia thẳng (Xe hoặc Hậu)
        Piece attackerRook = Piece.of(attackerColor, PieceType.ROOK);
        Piece attackerQueen = Piece.of(attackerColor, PieceType.QUEEN);
        for (int[] dir : ORTHOGONAL_DIRS) {
            int f = tf + dir[0];
            int r = tr + dir[1];
            while (f >= 0 && f < 8 && r >= 0 && r < 8) {
                Piece p = board[r * 8 + f];
                if (p != null) {
                    if (p == attackerRook || p == attackerQueen) {
                        return true;
                    }
                    break;
                }
                f += dir[0];
                r += dir[1];
            }
        }

        // 5. Tia chéo (Tượng hoặc Hậu)
        Piece attackerBishop = Piece.of(attackerColor, PieceType.BISHOP);
        for (int[] dir : DIAGONAL_DIRS) {
            int f = tf + dir[0];
            int r = tr + dir[1];
            while (f >= 0 && f < 8 && r >= 0 && r < 8) {
                Piece p = board[r * 8 + f];
                if (p != null) {
                    if (p == attackerBishop || p == attackerQueen) {
                        return true;
                    }
                    break;
                }
                f += dir[0];
                r += dir[1];
            }
        }

        return false;
    }

    public boolean isInCheck(Color color) {
        int kingSq = getKingSquareIndex(color);
        return kingSq >= 0 && isSquareAttacked(kingSq, color.opposite());
    }

    /**
     * Kiểm tra hòa tự động do không đủ lực lượng chiếu hết theo luật FIDE chuẩn:
     * K vs K, K+N vs K, K+B vs K, hoặc K+B vs K+B (mọi Tượng trên bàn cùng màu ô).
     */
    public boolean hasInsufficientMaterial() {
        int knights = 0;
        int bishops = 0;
        boolean hasLightBishop = false;
        boolean hasDarkBishop = false;

        for (int sq = 0; sq < 64; sq++) {
            Piece p = board[sq];
            if (p == null || p.getType() == PieceType.KING) {
                continue;
            }
            switch (p.getType()) {
                case PAWN, ROOK, QUEEN -> {
                    return false;
                }
                case KNIGHT -> knights++;
                case BISHOP -> {
                    bishops++;
                    if (Square.of(sq).isLightSquare()) {
                        hasLightBishop = true;
                    } else {
                        hasDarkBishop = true;
                    }
                }
                default -> {
                }
            }
        }

        if (knights == 0 && bishops == 0) {
            return true; // K vs K
        }
        if (knights == 1 && bishops == 0) {
            return true; // K+N vs K
        }
        if (knights == 0 && !(hasLightBishop && hasDarkBishop)) {
            return true; // K+B vs K hoặc mọi Tượng đều đứng trên ô cùng màu
        }
        return false;
    }

    public String toFen() {
        return Fen.toFen(this);
    }
}
