package com.tiqi.tiqichess.core;

/**
 * 12 hằng số quân cờ cụ thể (kết hợp {@link Color} và {@link PieceType}).
 * Dùng enum cố định để tránh cấp phát bộ nhớ khi chạy Perft và so sánh trực tiếp bằng {@code ==}.
 */
public enum Piece {
    WHITE_PAWN(Color.WHITE, PieceType.PAWN, 'P'),
    WHITE_KNIGHT(Color.WHITE, PieceType.KNIGHT, 'N'),
    WHITE_BISHOP(Color.WHITE, PieceType.BISHOP, 'B'),
    WHITE_ROOK(Color.WHITE, PieceType.ROOK, 'R'),
    WHITE_QUEEN(Color.WHITE, PieceType.QUEEN, 'Q'),
    WHITE_KING(Color.WHITE, PieceType.KING, 'K'),

    BLACK_PAWN(Color.BLACK, PieceType.PAWN, 'p'),
    BLACK_KNIGHT(Color.BLACK, PieceType.KNIGHT, 'n'),
    BLACK_BISHOP(Color.BLACK, PieceType.BISHOP, 'b'),
    BLACK_ROOK(Color.BLACK, PieceType.ROOK, 'r'),
    BLACK_QUEEN(Color.BLACK, PieceType.QUEEN, 'q'),
    BLACK_KING(Color.BLACK, PieceType.KING, 'k');

    private static final Piece[][] BY_COLOR_AND_TYPE = new Piece[2][6];

    static {
        for (Piece p : values()) {
            BY_COLOR_AND_TYPE[p.color.ordinal()][p.type.ordinal()] = p;
        }
    }

    private final Color color;
    private final PieceType type;
    private final char fenChar;

    Piece(Color color, PieceType type, char fenChar) {
        this.color = color;
        this.type = type;
        this.fenChar = fenChar;
    }

    public Color getColor() {
        return color;
    }

    public PieceType getType() {
        return type;
    }

    public char getFenChar() {
        return fenChar;
    }

    public static Piece of(Color color, PieceType type) {
        return BY_COLOR_AND_TYPE[color.ordinal()][type.ordinal()];
    }

    public static Piece fromFenChar(char c) {
        Color color = Character.isUpperCase(c) ? Color.WHITE : Color.BLACK;
        PieceType type = PieceType.fromChar(c);
        return of(color, type);
    }
}
