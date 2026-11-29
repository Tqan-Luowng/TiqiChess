package com.tiqi.tiqichess.core;

/**
 * Màu quân cờ / bên cầm quân trong ván đấu.
 */
public enum Color {
    WHITE('w', "Trắng"),
    BLACK('b', "Đen");

    private final char fenChar;
    private final String vietnameseName;

    Color(char fenChar, String vietnameseName) {
        this.fenChar = fenChar;
        this.vietnameseName = vietnameseName;
    }

    public Color opposite() {
        return this == WHITE ? BLACK : WHITE;
    }

    public char getFenChar() {
        return fenChar;
    }

    public String getVietnameseName() {
        return vietnameseName;
    }

    public static Color fromFenChar(char c) {
        return switch (Character.toLowerCase(c)) {
            case 'w' -> WHITE;
            case 'b' -> BLACK;
            default -> throw new IllegalArgumentException("Màu FEN không hợp lệ: " + c);
        };
    }
}
