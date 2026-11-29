package com.tiqi.tiqichess.data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Gói dữ liệu tổng hợp cho toàn bộ biểu đồ và thẻ chỉ số trên màn hình Thống kê.
 */
public record StatsDashboardData(
        int totalGames,
        int wins,
        int draws,
        int losses,
        int whiteGames,
        int whiteWins,
        int whiteDraws,
        int whiteLosses,
        int blackGames,
        int blackWins,
        int blackDraws,
        int blackLosses,
        double castledRatePct,
        int kingSideCastles,
        int queenSideCastles,
        double avgCastleMoveNumber,
        double avgChecksGiven,
        double avgChecksReceived,
        double queenLostRatePct,
        double queenLostInLossesRatePct,
        double queenTradedRatePct,
        int analyzedGames,
        double avgAccuracy,
        double avgBlunders,
        double avgMistakes,
        Double avgFirstBlunderPly,
        List<LevelWinRateRow> byLevel,
        List<AccuracyPoint> accuracyTrend,
        Map<String, Integer> terminationDistribution,
        List<String> insights
) {
    public record LevelWinRateRow(
            int levelId,
            String levelName,
            int approxElo,
            int wins,
            int draws,
            int losses
    ) {
        public int total() {
            return wins + draws + losses;
        }
    }

    public record AccuracyPoint(
            long gameId,
            int gameNumber,
            LocalDateTime startedAt,
            String levelName,
            String outcome,
            double playerAccuracy
    ) {
    }
}
