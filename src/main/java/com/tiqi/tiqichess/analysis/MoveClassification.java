package com.tiqi.tiqichess.analysis;

/**
 * Đủ 11 nhãn đánh giá chất lượng nước đi theo chuẩn **Chess.com Classification V2**:
 * {@code Brilliant (!!)}, {@code Great (!)}, {@code Best (★)}, {@code Excellent (✓)}, {@code Good (•)},
 * {@code Book (Bk)}, {@code Forced (→)}, {@code Inaccuracy (?!)}, {@code Mistake (?)}, {@code Miss (✕)}, {@code Blunder (??)}.
 */
public enum MoveClassification {
    BRILLIANT("Brilliant", "Thí quân xuất sắc", "#1baca6", "!!"),
    GREAT("Great", "Nước xuất sắc", "#5c8bb0", "!"),
    BEST("Best", "Nước tốt nhất", "#81b64c", "★"),
    EXCELLENT("Excellent", "Rất tốt", "#96bc4b", "✓"),
    GOOD("Good", "Tốt", "#97af8b", "•"),
    BOOK("Book", "Lý thuyết khai cuộc", "#a88865", "Bk"),
    FORCED("Forced", "Nước bắt buộc", "#8b949e", "→"),
    INACCURACY("Inaccuracy", "Chưa chính xác", "#f7c631", "?!"),
    MISTAKE("Mistake", "Sai lầm", "#e58f2a", "?"),
    MISS("Miss", "Bỏ lỡ cơ hội", "#ff7769", "✕"),
    BLUNDER("Blunder", "Nước ngớ ngẩn", "#ca3431", "??");

    private final String code;
    private final String vietnameseLabel;
    private final String badgeColorHex;
    private final String symbol;

    MoveClassification(String code, String vietnameseLabel, String badgeColorHex, String symbol) {
        this.code = code;
        this.vietnameseLabel = vietnameseLabel;
        this.badgeColorHex = badgeColorHex;
        this.symbol = symbol;
    }

    public String getCode() {
        return code;
    }

    public String getVietnameseLabel() {
        return vietnameseLabel;
    }

    public String getBadgeColorHex() {
        return badgeColorHex;
    }

    public String getSymbol() {
        return symbol;
    }

    /** Trả về {@code true} với các nước tối ưu không cần vẽ mũi tên sửa lỗi đè lên bàn cờ. */
    public boolean isOptimalOrTheory() {
        return this == BRILLIANT || this == GREAT || this == BEST || this == BOOK || this == FORCED;
    }

    public static MoveClassification fromCode(String dbValue) {
        if (dbValue == null || dbValue.isBlank()) {
            return null;
        }
        for (MoveClassification mc : values()) {
            if (mc.name().equalsIgnoreCase(dbValue.trim()) || mc.code.equalsIgnoreCase(dbValue.trim())) {
                return mc;
            }
        }
        return null;
    }
}
