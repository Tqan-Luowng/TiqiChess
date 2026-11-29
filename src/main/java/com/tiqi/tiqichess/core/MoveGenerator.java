package com.tiqi.tiqichess.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bộ sinh nước đi hợp lệ (sinh pseudo-legal rồi lọc qua {@code makeMove}/{@code unmakeMove})
 * cùng bộ kiểm chứng chuẩn {@code perft} và {@code perftDivide}.
 */
public final class MoveGenerator {
    private static final int[][] KNIGHT_DELTAS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
            {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };
    private static final int[][] KING_DELTAS = {
            {-1, -1}, {0, -1}, {1, -1},
            {-1, 0},           {1, 0},
            {-1, 1},  {0, 1},  {1, 1}
    };
    private static final int[][] ROOK_DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] BISHOP_DIRS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] QUEEN_DIRS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    private MoveGenerator() {
    }

    /**
     * Trả về toàn bộ các nước đi hợp lệ (không để Vua bên vừa đi bị chiếu).
     */
    public static List<Move> generateLegalMoves(Position pos) {
        List<Move> pseudo = new ArrayList<>(64);
        generatePseudoLegalMoves(pos, pseudo);

        Color mover = pos.getSideToMove();
        List<Move> legal = new ArrayList<>(pseudo.size());
        for (int i = 0; i < pseudo.size(); i++) {
            Move move = pseudo.get(i);
            pos.makeMove(move);
            if (!pos.isInCheck(mover)) {
                legal.add(move);
            }
            pos.unmakeMove(move);
        }
        return legal;
    }

    /**
     * Lọc các nước hợp lệ xuất phát từ một ô cụ thể (phục vụ tô sáng trên {@code BoardView}).
     */
    public static List<Move> generateLegalMovesFrom(Position pos, Square from) {
        List<Move> all = generateLegalMoves(pos);
        List<Move> filtered = new ArrayList<>(28);
        for (Move m : all) {
            if (m.from().equals(from)) {
                filtered.add(m);
            }
        }
        return filtered;
    }

    /**
     * Tìm nước đi hợp lệ khớp với chuỗi UCI (ví dụ {@code e2e4}, {@code e7e8q}).
     */
    public static Move findLegalMoveByUci(Position pos, String uci) {
        if (uci == null) {
            return null;
        }
        String normalized = uci.trim().toLowerCase();
        for (Move m : generateLegalMoves(pos)) {
            if (m.toUci().equals(normalized)) {
                return m;
            }
        }
        return null;
    }

    public static void generatePseudoLegalMoves(Position pos, List<Move> out) {
        Color us = pos.getSideToMove();
        for (int sq = 0; sq < 64; sq++) {
            Piece p = pos.getPiece(sq);
            if (p == null || p.getColor() != us) {
                continue;
            }
            Square from = Square.of(sq);
            switch (p.getType()) {
                case PAWN -> generatePawnMoves(pos, from, us, out);
                case KNIGHT -> generateLeaperMoves(pos, from, us, KNIGHT_DELTAS, out);
                case BISHOP -> generateSlidingMoves(pos, from, us, BISHOP_DIRS, out);
                case ROOK -> generateSlidingMoves(pos, from, us, ROOK_DIRS, out);
                case QUEEN -> generateSlidingMoves(pos, from, us, QUEEN_DIRS, out);
                case KING -> {
                    generateLeaperMoves(pos, from, us, KING_DELTAS, out);
                    generateCastlingMoves(pos, us, out);
                }
            }
        }
    }

    private static void generatePawnMoves(Position pos, Square from, Color us, List<Move> out) {
        int dir = us == Color.WHITE ? 1 : -1;
        int startRank = us == Color.WHITE ? 1 : 6;
        int promoRank = us == Color.WHITE ? 7 : 0;

        int f = from.file();
        int r = from.rank();
        int nextRank = r + dir;
        if (nextRank < 0 || nextRank >= 8) {
            return;
        }

        // 1. Tiến thẳng 1 ô (và 2 ô từ hàng xuất phát)
        Square oneStep = Square.of(f, nextRank);
        if (pos.getPiece(oneStep) == null) {
            if (nextRank == promoRank) {
                addPromotions(from, oneStep, false, out);
            } else {
                out.add(Move.normal(from, oneStep));
                if (r == startRank) {
                    Square twoStep = Square.of(f, r + 2 * dir);
                    if (pos.getPiece(twoStep) == null) {
                        out.add(Move.doublePawnPush(from, twoStep));
                    }
                }
            }
        }

        // 2. Ăn chéo trái / phải & bắt tốt qua đường (En Passant)
        int epSq = pos.getEnPassantSq();
        for (int df = -1; df <= 1; df += 2) {
            int cf = f + df;
            if (cf < 0 || cf >= 8) {
                continue;
            }
            Square target = Square.of(cf, nextRank);
            Piece occupant = pos.getPiece(target);
            if (occupant != null && occupant.getColor() != us) {
                if (nextRank == promoRank) {
                    addPromotions(from, target, true, out);
                } else {
                    out.add(Move.capture(from, target));
                }
            } else if (target.index() == epSq) {
                out.add(Move.enPassant(from, target));
            }
        }
    }

    private static void addPromotions(Square from, Square to, boolean capture, List<Move> out) {
        for (PieceType promo : PieceType.PROMOTION_TYPES) {
            out.add(Move.promotion(from, to, promo, capture));
        }
    }

    private static void generateLeaperMoves(Position pos, Square from, Color us, int[][] deltas, List<Move> out) {
        int f = from.file();
        int r = from.rank();
        for (int[] d : deltas) {
            int nf = f + d[0];
            int nr = r + d[1];
            if (nf < 0 || nf >= 8 || nr < 0 || nr >= 8) {
                continue;
            }
            Square to = Square.of(nf, nr);
            Piece target = pos.getPiece(to);
            if (target == null) {
                out.add(Move.normal(from, to));
            } else if (target.getColor() != us) {
                out.add(Move.capture(from, to));
            }
        }
    }

    private static void generateSlidingMoves(Position pos, Square from, Color us, int[][] dirs, List<Move> out) {
        int f = from.file();
        int r = from.rank();
        for (int[] dir : dirs) {
            int nf = f + dir[0];
            int nr = r + dir[1];
            while (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
                Square to = Square.of(nf, nr);
                Piece target = pos.getPiece(to);
                if (target == null) {
                    out.add(Move.normal(from, to));
                } else {
                    if (target.getColor() != us) {
                        out.add(Move.capture(from, to));
                    }
                    break;
                }
                nf += dir[0];
                nr += dir[1];
            }
        }
    }

    private static void generateCastlingMoves(Position pos, Color us, List<Move> out) {
        Color them = us.opposite();
        if (us == Color.WHITE) {
            if (pos.getPiece(4) != Piece.WHITE_KING || pos.isSquareAttacked(4, them)) {
                return;
            }
            if (pos.canCastle(Position.CASTLE_WHITE_KING)
                    && pos.getPiece(7) == Piece.WHITE_ROOK
                    && pos.getPiece(5) == null
                    && pos.getPiece(6) == null
                    && !pos.isSquareAttacked(5, them)
                    && !pos.isSquareAttacked(6, them)) {
                out.add(Move.castleKingSide(Square.of(4), Square.of(6)));
            }
            if (pos.canCastle(Position.CASTLE_WHITE_QUEEN)
                    && pos.getPiece(0) == Piece.WHITE_ROOK
                    && pos.getPiece(1) == null
                    && pos.getPiece(2) == null
                    && pos.getPiece(3) == null
                    && !pos.isSquareAttacked(3, them)
                    && !pos.isSquareAttacked(2, them)) {
                out.add(Move.castleQueenSide(Square.of(4), Square.of(2)));
            }
        } else {
            if (pos.getPiece(60) != Piece.BLACK_KING || pos.isSquareAttacked(60, them)) {
                return;
            }
            if (pos.canCastle(Position.CASTLE_BLACK_KING)
                    && pos.getPiece(63) == Piece.BLACK_ROOK
                    && pos.getPiece(61) == null
                    && pos.getPiece(62) == null
                    && !pos.isSquareAttacked(61, them)
                    && !pos.isSquareAttacked(62, them)) {
                out.add(Move.castleKingSide(Square.of(60), Square.of(62)));
            }
            if (pos.canCastle(Position.CASTLE_BLACK_QUEEN)
                    && pos.getPiece(56) == Piece.BLACK_ROOK
                    && pos.getPiece(57) == null
                    && pos.getPiece(58) == null
                    && pos.getPiece(59) == null
                    && !pos.isSquareAttacked(59, them)
                    && !pos.isSquareAttacked(58, them)) {
                out.add(Move.castleQueenSide(Square.of(60), Square.of(58)));
            }
        }
    }

    /**
     * Đếm tổng số nút lá ở độ sâu {@code depth} để kiểm chứng luật cờ (Perft).
     */
    public static long perft(Position pos, int depth) {
        if (depth <= 0) {
            return 1L;
        }
        List<Move> legal = generateLegalMoves(pos);
        if (depth == 1) {
            return legal.size();
        }
        long nodes = 0L;
        for (int i = 0; i < legal.size(); i++) {
            Move m = legal.get(i);
            pos.makeMove(m);
            nodes += perft(pos, depth - 1);
            pos.unmakeMove(m);
        }
        return nodes;
    }

    /**
     * Perft Divide: trả về số nút con của từng nước gốc để đối chiếu trực tiếp với {@code go perft N} của Stockfish.
     */
    public static Map<String, Long> perftDivide(Position pos, int depth) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Move m : generateLegalMoves(pos)) {
            pos.makeMove(m);
            long count = depth <= 1 ? 1L : perft(pos, depth - 1);
            pos.unmakeMove(m);
            result.put(m.toUci(), count);
        }
        return result;
    }
}
