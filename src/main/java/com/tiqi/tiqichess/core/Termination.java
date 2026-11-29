package com.tiqi.tiqichess.core;

/**
 * Lý do kết thúc ván cờ (khớp trực tiếp với cột {@code Games.Termination} trong MS SQL Server).
 */
public enum Termination {
    CHECKMATE("Chiếu hết"),
    STALEMATE("Hết nước đi (Stalemate)"),
    RESIGN("Xin thua"),
    THREEFOLD("Hòa do lặp thế cờ 3 lần"),
    FIFTY_MOVE("Hòa theo luật 50 nước"),
    INSUFFICIENT("Hòa do không đủ quân chiếu hết"),
    AGREED("Hòa thỏa thuận"),
    ABANDONED("Bỏ dở ván đấu");

    private final String description;

    Termination(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
