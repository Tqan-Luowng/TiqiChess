package com.tiqi.tiqichess.data;

/**
 * Bản ghi thô của một hàng trong bảng {@code Moves} để tái dựng lại ván đấu & màn hình Review từ DB.
 */
public record StoredMoveRow(
        long gameId,
        int ply,
        char side,
        String uci,
        String san,
        String fenAfter,
        Character capturedPiece,
        boolean check,
        boolean mate,
        Character castleSide,
        boolean enPassant,
        Character promotion,
        int thinkTimeMs,
        Integer evalBeforeCp,
        Integer evalAfterCp,
        Integer mateIn,
        String bestMoveUci,
        Double winPctLoss,
        String classification
) {
}
