package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.PlayedMove;

/**
 * Kết quả phân tích chi tiết một nửa nước đi (ply) dùng cho màn hình Review và lưu vào bảng {@code Moves}.
 * Lưu ý: {@code evalBeforeWhiteCp}, {@code evalAfterWhiteCp} và {@code whiteMateInAfter} đều theo góc nhìn Trắng
 * để thanh Eval Bar và biểu đồ LineChart vẽ trực tiếp.
 */
public record AnalyzedMove(
        PlayedMove playedMove,
        int evalBeforeWhiteCp,
        int evalAfterWhiteCp,
        Integer whiteMateInAfter,
        String bestMoveUci,
        double winPctLoss,
        double moveAccuracy,
        MoveClassification classification
) {
}
