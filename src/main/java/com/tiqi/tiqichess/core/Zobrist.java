package com.tiqi.tiqichess.core;

/**
 * Bảng hằng số băm Zobrist 64-bit sinh tiền định bằng SplitMix64 (seed cố định),
 * phục vụ phát hiện lặp thế cờ 3 lần trong {@link Game}.
 */
public final class Zobrist {
    private static final long[][] PIECE_SQUARE = new long[12][64];
    private static final long BLACK_TO_MOVE;
    private static final long[] CASTLING = new long[16];
    private static final long[] EN_PASSANT_FILE = new long[8];

    static {
        long state = 0x54495149_43484553L; // "TIQICHES"
        for (int p = 0; p < 12; p++) {
            for (int sq = 0; sq < 64; sq++) {
                state = nextSplitMix64(state);
                PIECE_SQUARE[p][sq] = state;
            }
        }
        state = nextSplitMix64(state);
        BLACK_TO_MOVE = state;
        for (int c = 0; c < 16; c++) {
            state = nextSplitMix64(state);
            CASTLING[c] = state;
        }
        for (int f = 0; f < 8; f++) {
            state = nextSplitMix64(state);
            EN_PASSANT_FILE[f] = state;
        }
    }

    private Zobrist() {
    }

    private static long nextSplitMix64(long x) {
        long z = (x + 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static long pieceSquare(Piece piece, int squareIndex) {
        return PIECE_SQUARE[piece.ordinal()][squareIndex];
    }

    public static long blackToMove() {
        return BLACK_TO_MOVE;
    }

    public static long castling(int castlingRights) {
        return CASTLING[castlingRights & 0xF];
    }

    public static long enPassantFile(int file) {
        return EN_PASSANT_FILE[file & 7];
    }
}
