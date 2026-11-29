package com.tiqi.tiqichess.data;

import com.tiqi.tiqichess.core.Color;

import java.time.LocalDateTime;

/**
 * Dữ liệu tóm tắt một ván đấu đọc từ bảng {@code Games} + {@code BotLevels} cho màn Lịch sử & Review.
 */
public record GameSummaryRecord(
        long gameId,
        int playerId,
        String playerName,
        int levelId,
        String levelName,
        Color playerColor,
        String startFen,
        String result,
        String termination,
        String playerOutcome,
        LocalDateTime startedAt,
        LocalDateTime endedAt,
        int totalPlies,
        String pgn,
        Double playerAccuracy,
        Double botAccuracy,
        String analysisStatus
) {
    public boolean isAnalyzed() {
        return "DONE".equalsIgnoreCase(analysisStatus) && playerAccuracy != null;
    }
}
