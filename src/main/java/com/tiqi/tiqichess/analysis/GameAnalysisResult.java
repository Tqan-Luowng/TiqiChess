package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Color;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Gói kết quả phân tích hoàn chỉnh của cả ván đấu: danh sách từng nước đã chấm nhãn,
 * độ chính xác 2 bên và bảng đếm số lượng từng nhãn cho màn tổng kết Review.
 */
public record GameAnalysisResult(
        List<AnalyzedMove> analyzedMoves,
        double whiteAccuracy,
        double blackAccuracy,
        Map<MoveClassification, Integer> whiteCounts,
        Map<MoveClassification, Integer> blackCounts
) {
    public double accuracyFor(Color side) {
        return side == Color.WHITE ? whiteAccuracy : blackAccuracy;
    }

    public Map<MoveClassification, Integer> countsFor(Color side) {
        return side == Color.WHITE ? whiteCounts : blackCounts;
    }

    public static Map<MoveClassification, Integer> emptyCounts() {
        Map<MoveClassification, Integer> map = new EnumMap<>(MoveClassification.class);
        for (MoveClassification mc : MoveClassification.values()) {
            map.put(mc, 0);
        }
        return map;
    }
}
