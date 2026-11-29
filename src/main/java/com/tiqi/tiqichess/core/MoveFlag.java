package com.tiqi.tiqichess.core;

/**
 * Cờ phân loại đặc tính của một nước đi để xử lý chính xác trong {@code makeMove}/{@code unmakeMove}
 * và trích xuất thống kê ván đấu.
 */
public enum MoveFlag {
    NORMAL,
    CAPTURE,
    DOUBLE_PAWN_PUSH,
    EN_PASSANT,
    CASTLE_KING_SIDE,
    CASTLE_QUEEN_SIDE,
    PROMOTION,
    PROMOTION_CAPTURE
}
