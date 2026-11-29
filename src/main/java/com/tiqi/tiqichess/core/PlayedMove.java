package com.tiqi.tiqichess.core;

/**
 * Bản ghi đầy đủ thông tin một nửa nước đi (ply) đã thực hiện trong {@link Game},
 * phục vụ hiển thị biên bản, lưu bảng {@code Moves} và trích xuất {@code GameStats}.
 */
public record PlayedMove(
        int ply,
        Color side,
        Move move,
        Piece movingPiece,
        String uci,
        String san,
        String fenBefore,
        String fenAfter,
        int legalMovesCountBefore,
        Piece capturedPiece,
        boolean check,
        boolean mate,
        Character castleSide,
        boolean enPassant,
        Character promotionChar,
        int thinkTimeMs
) {
    /** Trả về ký tự loại quân bị ăn viết hoa ('P','N','B','R','Q') hoặc {@code null}. */
    public Character capturedPieceSymbol() {
        if (capturedPiece == null) {
            return null;
        }
        return Character.toUpperCase(capturedPiece.getType().getSymbol());
    }
}
