package com.tiqi.tiqichess.core;

/**
 * Kết quả tổng quát của một ván cờ cùng ký hiệu chuẩn PGN.
 */
public enum GameResult {
    IN_PROGRESS("*", "Đang diễn ra"),
    WHITE_WIN("1-0", "Trắng thắng"),
    BLACK_WIN("0-1", "Đen thắng"),
    DRAW("1/2-1/2", "Hòa");

    private final String pgnToken;
    private final String description;

    GameResult(String pgnToken, String description) {
        this.pgnToken = pgnToken;
        this.description = description;
    }

    public String getPgnToken() {
        return pgnToken;
    }

    public String getDescription() {
        return description;
    }

    public boolean isOver() {
        return this != IN_PROGRESS;
    }

    /**
     * Quy đổi sang kết quả góc nhìn người chơi ({@code WIN}, {@code LOSS}, {@code DRAW}, {@code ABANDONED})
     * khớp cột {@code Games.PlayerOutcome}.
     */
    public String toPlayerOutcome(Color playerColor, Termination termination) {
        if (termination == Termination.ABANDONED) {
            return "ABANDONED";
        }
        return switch (this) {
            case WHITE_WIN -> playerColor == Color.WHITE ? "WIN" : "LOSS";
            case BLACK_WIN -> playerColor == Color.BLACK ? "WIN" : "LOSS";
            case DRAW -> "DRAW";
            case IN_PROGRESS -> "ABANDONED";
        };
    }
}
