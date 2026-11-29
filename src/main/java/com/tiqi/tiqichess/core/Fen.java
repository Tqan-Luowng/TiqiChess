package com.tiqi.tiqichess.core;

import java.util.Objects;

/**
 * Đọc và ghi định dạng FEN (Forsyth–Edwards Notation) chuẩn 6 trường.
 */
public final class Fen {
    public static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private Fen() {
    }

    public static Position parse(String fen) {
        Objects.requireNonNull(fen, "FEN không được null");
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 4) {
            throw new IllegalArgumentException("FEN thiếu trường bắt buộc: " + fen);
        }

        Position pos = new Position();
        String[] ranks = parts[0].split("/");
        if (ranks.length != 8) {
            throw new IllegalArgumentException("FEN phải có đúng 8 hàng: " + fen);
        }

        for (int rIdx = 0; rIdx < 8; rIdx++) {
            int rank = 7 - rIdx;
            String rankStr = ranks[rIdx];
            int file = 0;
            for (int i = 0; i < rankStr.length(); i++) {
                char c = rankStr.charAt(i);
                if (c >= '1' && c <= '8') {
                    file += (c - '0');
                } else {
                    if (file >= 8) {
                        throw new IllegalArgumentException("Hàng FEN vượt quá 8 cột: " + rankStr);
                    }
                    Piece piece = Piece.fromFenChar(c);
                    pos.setPiece(rank * 8 + file, piece);
                    file++;
                }
            }
            if (file != 8) {
                throw new IllegalArgumentException("Hàng FEN không đủ 8 cột: " + rankStr);
            }
        }

        if (pos.getKingSquareIndex(Color.WHITE) < 0 || pos.getKingSquareIndex(Color.BLACK) < 0) {
            throw new IllegalArgumentException("FEN phải có đủ cả Vua Trắng và Vua Đen: " + fen);
        }

        pos.setSideToMove(Color.fromFenChar(parts[1].charAt(0)));

        int castling = 0;
        String castlingStr = parts[2];
        if (!castlingStr.equals("-")) {
            for (int i = 0; i < castlingStr.length(); i++) {
                switch (castlingStr.charAt(i)) {
                    case 'K' -> castling |= Position.CASTLE_WHITE_KING;
                    case 'Q' -> castling |= Position.CASTLE_WHITE_QUEEN;
                    case 'k' -> castling |= Position.CASTLE_BLACK_KING;
                    case 'q' -> castling |= Position.CASTLE_BLACK_QUEEN;
                    default -> throw new IllegalArgumentException("Ký tự nhập thành không hợp lệ: " + castlingStr);
                }
            }
        }
        pos.setCastlingRights(castling);

        String epStr = parts[3];
        if (epStr.equals("-")) {
            pos.setEnPassantSq(-1);
        } else {
            pos.setEnPassantSq(Square.fromAlgebraic(epStr).index());
        }

        pos.setHalfmoveClock(parts.length >= 5 ? Integer.parseInt(parts[4]) : 0);
        pos.setFullmoveNumber(parts.length >= 6 ? Math.max(1, Integer.parseInt(parts[5])) : 1);
        pos.refreshZobristKey();
        return pos;
    }

    public static String toFen(Position pos) {
        StringBuilder sb = new StringBuilder(80);
        for (int rank = 7; rank >= 0; rank--) {
            int empty = 0;
            for (int file = 0; file < 8; file++) {
                Piece p = pos.getPiece(rank * 8 + file);
                if (p == null) {
                    empty++;
                } else {
                    if (empty > 0) {
                        sb.append(empty);
                        empty = 0;
                    }
                    sb.append(p.getFenChar());
                }
            }
            if (empty > 0) {
                sb.append(empty);
            }
            if (rank > 0) {
                sb.append('/');
            }
        }

        sb.append(' ').append(pos.getSideToMove().getFenChar()).append(' ');

        int cr = pos.getCastlingRights();
        if (cr == 0) {
            sb.append('-');
        } else {
            if ((cr & Position.CASTLE_WHITE_KING) != 0) sb.append('K');
            if ((cr & Position.CASTLE_WHITE_QUEEN) != 0) sb.append('Q');
            if ((cr & Position.CASTLE_BLACK_KING) != 0) sb.append('k');
            if ((cr & Position.CASTLE_BLACK_QUEEN) != 0) sb.append('q');
        }

        sb.append(' ');
        if (pos.getEnPassantSq() >= 0) {
            sb.append(Square.of(pos.getEnPassantSq()).toAlgebraic());
        } else {
            sb.append('-');
        }

        sb.append(' ').append(pos.getHalfmoveClock());
        sb.append(' ').append(pos.getFullmoveNumber());
        return sb.toString();
    }
}
