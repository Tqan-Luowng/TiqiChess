package com.tiqi.tiqichess.core;

import java.util.List;

/**
 * Sinh và đọc ký hiệu đại số chuẩn SAN (Standard Algebraic Notation),
 * hỗ trợ đầy đủ phân biệt quân cùng loại ({@code Nbd2}, {@code R1e1}, {@code Qh4e1}),
 * nhập thành ({@code O-O}, {@code O-O-O}), phong cấp ({@code =Q}), chiếu ({@code +}) và chiếu hết ({@code #}).
 */
public final class San {
    private San() {
    }

    public static String toSan(Position posBefore, Move move) {
        List<Move> legalMoves = MoveGenerator.generateLegalMoves(posBefore);
        return toSan(posBefore, move, legalMoves);
    }

    public static String toSan(Position posBefore, Move move, List<Move> legalMoves) {
        StringBuilder sb = new StringBuilder(10);

        if (move.flag() == MoveFlag.CASTLE_KING_SIDE) {
            sb.append("O-O");
        } else if (move.flag() == MoveFlag.CASTLE_QUEEN_SIDE) {
            sb.append("O-O-O");
        } else {
            Piece moving = posBefore.getPiece(move.from());
            PieceType type = moving.getType();

            if (type == PieceType.PAWN) {
                if (move.isCapture()) {
                    sb.append(move.from().fileChar()).append('x');
                }
                sb.append(move.to().toAlgebraic());
                if (move.isPromotion()) {
                    sb.append('=').append(move.promotion().getSanSymbol());
                }
            } else {
                sb.append(type.getSanSymbol());

                boolean ambiguous = false;
                boolean sameFile = false;
                boolean sameRank = false;
                for (Move candidate : legalMoves) {
                    if (candidate.equals(move) || !candidate.to().equals(move.to())) {
                        continue;
                    }
                    Piece other = posBefore.getPiece(candidate.from());
                    if (other != null && other.getType() == type) {
                        ambiguous = true;
                        if (candidate.from().file() == move.from().file()) {
                            sameFile = true;
                        }
                        if (candidate.from().rank() == move.from().rank()) {
                            sameRank = true;
                        }
                    }
                }

                if (ambiguous) {
                    if (!sameFile) {
                        sb.append(move.from().fileChar());
                    } else if (!sameRank) {
                        sb.append(move.from().rankChar());
                    } else {
                        sb.append(move.from().toAlgebraic());
                    }
                }

                if (move.isCapture()) {
                    sb.append('x');
                }
                sb.append(move.to().toAlgebraic());
            }
        }

        posBefore.makeMove(move);
        Color opponent = posBefore.getSideToMove();
        if (posBefore.isInCheck(opponent)) {
            List<Move> replies = MoveGenerator.generateLegalMoves(posBefore);
            sb.append(replies.isEmpty() ? '#' : '+');
        }
        posBefore.unmakeMove(move);

        return sb.toString();
    }

    public static Move parseSan(Position pos, String san) {
        if (san == null || san.isBlank()) {
            throw new IllegalArgumentException("Chuỗi SAN rỗng");
        }
        String normalized = normalizeSan(san);
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        for (Move candidate : legal) {
            String candidateSan = normalizeSan(toSan(pos, candidate, legal));
            if (candidateSan.equals(normalized)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Không tìm thấy nước hợp lệ cho SAN: " + san);
    }

    private static String normalizeSan(String s) {
        String cleaned = s.trim()
                .replace("0-0-0", "O-O-O")
                .replace("0-0", "O-O")
                .replaceAll("[+#!?]+$", "");
        return cleaned;
    }
}
