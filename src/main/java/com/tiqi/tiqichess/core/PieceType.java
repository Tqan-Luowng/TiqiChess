package com.tiqi.tiqichess.core;

import java.util.List;

/**
 * 6 loại quân cờ tiêu chuẩn cùng ký hiệu UCI/SAN và giá trị vật chất tương đối.
 */
public enum PieceType {
    PAWN('p', "", 1, "Tốt"),
    KNIGHT('n', "N", 3, "Mã"),
    BISHOP('b', "B", 3, "Tượng"),
    ROOK('r', "R", 5, "Xe"),
    QUEEN('q', "Q", 9, "Hậu"),
    KING('k', "K", 0, "Vua");

    public static final List<PieceType> PROMOTION_TYPES = List.of(QUEEN, ROOK, BISHOP, KNIGHT);

    private final char symbol;
    private final String sanSymbol;
    private final int materialValue;
    private final String vietnameseName;

    PieceType(char symbol, String sanSymbol, int materialValue, String vietnameseName) {
        this.symbol = symbol;
        this.sanSymbol = sanSymbol;
        this.materialValue = materialValue;
        this.vietnameseName = vietnameseName;
    }

    public char getSymbol() {
        return symbol;
    }

    public String getSanSymbol() {
        return sanSymbol;
    }

    public int getMaterialValue() {
        return materialValue;
    }

    public String getVietnameseName() {
        return vietnameseName;
    }

    public static PieceType fromChar(char c) {
        return switch (Character.toLowerCase(c)) {
            case 'p' -> PAWN;
            case 'n' -> KNIGHT;
            case 'b' -> BISHOP;
            case 'r' -> ROOK;
            case 'q' -> QUEEN;
            case 'k' -> KING;
            default -> throw new IllegalArgumentException("Ký tự quân không hợp lệ: " + c);
        };
    }
}
