package com.tiqi.tiqichess.core;

import java.util.Objects;

/**
 * Biểu diễn bất biến một nước đi trong cờ vua (gồm ô đi, ô đến, quân phong cấp nếu có và cờ đặc biệt).
 */
public record Move(Square from, Square to, PieceType promotion, MoveFlag flag) {

    public Move {
        Objects.requireNonNull(from, "from không được null");
        Objects.requireNonNull(to, "to không được null");
        Objects.requireNonNull(flag, "flag không được null");
    }

    public static Move normal(Square from, Square to) {
        return new Move(from, to, null, MoveFlag.NORMAL);
    }

    public static Move capture(Square from, Square to) {
        return new Move(from, to, null, MoveFlag.CAPTURE);
    }

    public static Move doublePawnPush(Square from, Square to) {
        return new Move(from, to, null, MoveFlag.DOUBLE_PAWN_PUSH);
    }

    public static Move enPassant(Square from, Square to) {
        return new Move(from, to, null, MoveFlag.EN_PASSANT);
    }

    public static Move castleKingSide(Square from, Square to) {
        return new Move(from, to, null, MoveFlag.CASTLE_KING_SIDE);
    }

    public static Move castleQueenSide(Square from, Square to) {
        return new Move(from, to, null, MoveFlag.CASTLE_QUEEN_SIDE);
    }

    public static Move promotion(Square from, Square to, PieceType promotion, boolean capture) {
        return new Move(from, to, promotion, capture ? MoveFlag.PROMOTION_CAPTURE : MoveFlag.PROMOTION);
    }

    public boolean isCapture() {
        return flag == MoveFlag.CAPTURE
                || flag == MoveFlag.EN_PASSANT
                || flag == MoveFlag.PROMOTION_CAPTURE;
    }

    public boolean isCastling() {
        return flag == MoveFlag.CASTLE_KING_SIDE || flag == MoveFlag.CASTLE_QUEEN_SIDE;
    }

    public boolean isEnPassant() {
        return flag == MoveFlag.EN_PASSANT;
    }

    public boolean isPromotion() {
        return promotion != null;
    }

    /** Trả về {@code 'K'}, {@code 'Q'}, hoặc {@code null} nếu không phải nước nhập thành. */
    public Character castleSide() {
        return switch (flag) {
            case CASTLE_KING_SIDE -> 'K';
            case CASTLE_QUEEN_SIDE -> 'Q';
            default -> null;
        };
    }

    /** Chuỗi chuẩn UCI (ví dụ {@code e2e4}, {@code e1g1}, {@code e7e8q}). */
    public String toUci() {
        String base = from.toAlgebraic() + to.toAlgebraic();
        return promotion != null ? base + promotion.getSymbol() : base;
    }

    @Override
    public String toString() {
        return toUci();
    }
}
