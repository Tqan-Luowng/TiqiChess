package com.tiqi.tiqichess.core;

import java.util.Objects;

/**
 * Ô bàn cờ 0..63 theo quy ước chuẩn:
 * <ul>
 *   <li>{@code file} = 0..7 tương ứng cột {@code a..h}</li>
 *   <li>{@code rank} = 0..7 tương ứng hàng {@code 1..8}</li>
 *   <li>{@code index = rank * 8 + file} (a1 = 0, h1 = 7, a8 = 56, h8 = 63)</li>
 * </ul>
 * Cấp phát sẵn 64 thể hiện bất biến (Flyweight pattern).
 */
public final class Square {
    private static final Square[] CACHE = new Square[64];

    static {
        for (int i = 0; i < 64; i++) {
            CACHE[i] = new Square(i);
        }
    }

    public static final Square A1 = of(0, 0);
    public static final Square E1 = of(4, 0);
    public static final Square H1 = of(7, 0);
    public static final Square A8 = of(0, 7);
    public static final Square E8 = of(4, 7);
    public static final Square H8 = of(7, 7);

    private final int index;

    private Square(int index) {
        this.index = index;
    }

    public static Square of(int index) {
        if (index < 0 || index >= 64) {
            throw new IllegalArgumentException("Chỉ số ô ngoài phạm vi 0..63: " + index);
        }
        return CACHE[index];
    }

    public static Square of(int file, int rank) {
        if (!isValid(file, rank)) {
            throw new IllegalArgumentException("Tọa độ ô không hợp lệ: file=" + file + ", rank=" + rank);
        }
        return CACHE[rank * 8 + file];
    }

    public static boolean isValid(int file, int rank) {
        return file >= 0 && file < 8 && rank >= 0 && rank < 8;
    }

    public static Square fromAlgebraic(String s) {
        Objects.requireNonNull(s, "Chuỗi tọa độ ô không được null");
        String trimmed = s.trim().toLowerCase();
        if (trimmed.length() != 2) {
            throw new IllegalArgumentException("Tọa độ đại số không hợp lệ: " + s);
        }
        int file = trimmed.charAt(0) - 'a';
        int rank = trimmed.charAt(1) - '1';
        return of(file, rank);
    }

    public int index() {
        return index;
    }

    public int file() {
        return index & 7;
    }

    public int rank() {
        return index >>> 3;
    }

    public char fileChar() {
        return (char) ('a' + file());
    }

    public char rankChar() {
        return (char) ('1' + rank());
    }

    /** Trả về {@code true} nếu là ô sáng màu trên bàn cờ chuẩn (a1 tối, h1 sáng). */
    public boolean isLightSquare() {
        return ((file() + rank()) & 1) != 0;
    }

    public String toAlgebraic() {
        return "" + fileChar() + rankChar();
    }

    @Override
    public String toString() {
        return toAlgebraic();
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Square other && this.index == other.index);
    }

    @Override
    public int hashCode() {
        return index;
    }
}
