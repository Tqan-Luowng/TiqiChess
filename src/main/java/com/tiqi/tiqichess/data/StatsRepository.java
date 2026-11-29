package com.tiqi.tiqichess.data;

import com.tiqi.tiqichess.analysis.InsightGenerator;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Truy vấn báo cáo thống kê tổng hợp từ SQL Server (sử dụng các bảng & VIEW {@code vw_WinRateByLevel},
 * {@code vw_AccuracyTrend}) có hỗ trợ lọc theo khoảng thời gian và mức Bot (mục 9.2 Spec).
 */
public final class StatsRepository {

    public StatsDashboardData loadDashboard(int playerId, Integer levelFilter, Integer recentDaysFilter) throws SQLException {
        LocalDateTime since = (recentDaysFilter != null && recentDaysFilter > 0)
                ? LocalDateTime.now().minusDays(recentDaysFilter)
                : null;

        // Mặc định nếu không chọn cụ thể Level 0 thì các chỉ số tổng không tính RandomEngine (LevelId = 0) theo mục 6.2b Spec
        boolean includeLevelZeroInTotals = (levelFilter != null && levelFilter == 0);

        StringBuilder filterClause = new StringBuilder(" WHERE g.PlayerId = ? AND g.PlayerOutcome IN ('WIN','DRAW','LOSS') ");
        if (!includeLevelZeroInTotals) {
            filterClause.append(" AND g.LevelId > 0 ");
        }
        if (levelFilter != null && levelFilter >= 0) {
            filterClause.append(" AND g.LevelId = ? ");
        }
        if (since != null) {
            filterClause.append(" AND g.StartedAt >= ? ");
        }

        try (Connection conn = DbConnection.getConnection()) {
            // 1. Chỉ số tổng hợp & hành động từ Games + GameStats
            String summarySql = """
                    SELECT
                        COUNT(*) AS TotalGames,
                        SUM(CASE WHEN g.PlayerOutcome = 'WIN'  THEN 1 ELSE 0 END) AS Wins,
                        SUM(CASE WHEN g.PlayerOutcome = 'DRAW' THEN 1 ELSE 0 END) AS Draws,
                        SUM(CASE WHEN g.PlayerOutcome = 'LOSS' THEN 1 ELSE 0 END) AS Losses,
                        SUM(CASE WHEN g.PlayerColor = 'W' THEN 1 ELSE 0 END) AS WhiteGames,
                        SUM(CASE WHEN g.PlayerColor = 'W' AND g.PlayerOutcome = 'WIN'  THEN 1 ELSE 0 END) AS WhiteWins,
                        SUM(CASE WHEN g.PlayerColor = 'W' AND g.PlayerOutcome = 'DRAW' THEN 1 ELSE 0 END) AS WhiteDraws,
                        SUM(CASE WHEN g.PlayerColor = 'W' AND g.PlayerOutcome = 'LOSS' THEN 1 ELSE 0 END) AS WhiteLosses,
                        SUM(CASE WHEN g.PlayerColor = 'B' THEN 1 ELSE 0 END) AS BlackGames,
                        SUM(CASE WHEN g.PlayerColor = 'B' AND g.PlayerOutcome = 'WIN'  THEN 1 ELSE 0 END) AS BlackWins,
                        SUM(CASE WHEN g.PlayerColor = 'B' AND g.PlayerOutcome = 'DRAW' THEN 1 ELSE 0 END) AS BlackDraws,
                        SUM(CASE WHEN g.PlayerColor = 'B' AND g.PlayerOutcome = 'LOSS' THEN 1 ELSE 0 END) AS BlackLosses,
                        SUM(CASE WHEN gs.CastleSide = 'K' THEN 1 ELSE 0 END) AS KingCastles,
                        SUM(CASE WHEN gs.CastleSide = 'Q' THEN 1 ELSE 0 END) AS QueenCastles,
                        AVG(CASE WHEN gs.CastlePly IS NOT NULL THEN (gs.CastlePly + 1.0) / 2.0 END) AS AvgCastleMove,
                        AVG(CAST(ISNULL(gs.ChecksGiven, 0) AS FLOAT)) AS AvgChecksGiven,
                        AVG(CAST(ISNULL(gs.ChecksReceived, 0) AS FLOAT)) AS AvgChecksReceived,
                        SUM(CASE WHEN gs.QueenLost = 1 THEN 1 ELSE 0 END) AS QueenLostCount,
                        SUM(CASE WHEN gs.QueenLost = 1 AND g.PlayerOutcome = 'LOSS' THEN 1 ELSE 0 END) AS QueenLostInLossCount,
                        SUM(CASE WHEN gs.QueenTraded = 1 THEN 1 ELSE 0 END) AS QueenTradedCount,
                        SUM(CASE WHEN g.AnalysisStatus = 'DONE' AND g.PlayerAccuracy IS NOT NULL THEN 1 ELSE 0 END) AS AnalyzedCount,
                        AVG(CASE WHEN g.AnalysisStatus = 'DONE' THEN CAST(g.PlayerAccuracy AS FLOAT) END) AS AvgAccuracy,
                        AVG(CASE WHEN g.AnalysisStatus = 'DONE' THEN CAST(gs.Blunders AS FLOAT) END) AS AvgBlunders,
                        AVG(CASE WHEN g.AnalysisStatus = 'DONE' THEN CAST(gs.Mistakes AS FLOAT) END) AS AvgMistakes,
                        AVG(CASE WHEN g.AnalysisStatus = 'DONE' AND gs.FirstBlunderPly IS NOT NULL THEN CAST(gs.FirstBlunderPly AS FLOAT) END) AS AvgFirstBlunderPly
                    FROM dbo.Games g
                    LEFT JOIN dbo.GameStats gs ON gs.GameId = g.GameId
                    """ + filterClause;

            int totalGames = 0, wins = 0, draws = 0, losses = 0;
            int whiteGames = 0, whiteWins = 0, whiteDraws = 0, whiteLosses = 0;
            int blackGames = 0, blackWins = 0, blackDraws = 0, blackLosses = 0;
            int kingCastles = 0, queenCastles = 0;
            double avgCastleMove = 0, avgChecksGiven = 0, avgChecksReceived = 0;
            int queenLostCount = 0, queenLostInLossCount = 0, queenTradedCount = 0;
            int analyzedGames = 0;
            double avgAccuracy = 0, avgBlunders = 0, avgMistakes = 0;
            Double avgFirstBlunderPly = null;

            try (PreparedStatement ps = conn.prepareStatement(summarySql)) {
                bindFilters(ps, playerId, levelFilter, since);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        totalGames = rs.getInt("TotalGames");
                        wins = rs.getInt("Wins");
                        draws = rs.getInt("Draws");
                        losses = rs.getInt("Losses");
                        whiteGames = rs.getInt("WhiteGames");
                        whiteWins = rs.getInt("WhiteWins");
                        whiteDraws = rs.getInt("WhiteDraws");
                        whiteLosses = rs.getInt("WhiteLosses");
                        blackGames = rs.getInt("BlackGames");
                        blackWins = rs.getInt("BlackWins");
                        blackDraws = rs.getInt("BlackDraws");
                        blackLosses = rs.getInt("BlackLosses");
                        kingCastles = rs.getInt("KingCastles");
                        queenCastles = rs.getInt("QueenCastles");
                        avgCastleMove = rs.getDouble("AvgCastleMove");
                        avgChecksGiven = rs.getDouble("AvgChecksGiven");
                        avgChecksReceived = rs.getDouble("AvgChecksReceived");
                        queenLostCount = rs.getInt("QueenLostCount");
                        queenLostInLossCount = rs.getInt("QueenLostInLossCount");
                        queenTradedCount = rs.getInt("QueenTradedCount");
                        analyzedGames = rs.getInt("AnalyzedCount");
                        avgAccuracy = rs.getDouble("AvgAccuracy");
                        avgBlunders = rs.getDouble("AvgBlunders");
                        avgMistakes = rs.getDouble("AvgMistakes");
                        double fbp = rs.getDouble("AvgFirstBlunderPly");
                        if (!rs.wasNull()) {
                            avgFirstBlunderPly = fbp;
                        }
                    }
                }
            }

            double castledRatePct = totalGames > 0 ? ((kingCastles + queenCastles) * 100.0 / totalGames) : 0.0;
            double queenLostRatePct = totalGames > 0 ? (queenLostCount * 100.0 / totalGames) : 0.0;
            double queenLostInLossesPct = losses > 0 ? (queenLostInLossCount * 100.0 / losses) : 0.0;
            double queenTradedRatePct = totalGames > 0 ? (queenTradedCount * 100.0 / totalGames) : 0.0;

            // 2. Thắng / Hòa / Thua theo từng Level Bot (bao gồm cả dòng Level 0 nếu có chơi, theo mục 6.2b Spec)
            List<StatsDashboardData.LevelWinRateRow> byLevel = new ArrayList<>();
            if (since == null && (levelFilter == null || levelFilter < 0)) {
                String viewSql = """
                        SELECT LevelId, LevelName, ApproxElo, Wins, Draws, Losses
                        FROM dbo.vw_WinRateByLevel
                        WHERE PlayerId = ?
                        ORDER BY LevelId ASC
                        """;
                try (PreparedStatement ps = conn.prepareStatement(viewSql)) {
                    ps.setInt(1, playerId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            byLevel.add(new StatsDashboardData.LevelWinRateRow(
                                    rs.getInt("LevelId"),
                                    rs.getString("LevelName"),
                                    rs.getInt("ApproxElo"),
                                    rs.getInt("Wins"),
                                    rs.getInt("Draws"),
                                    rs.getInt("Losses")
                            ));
                        }
                    }
                }
            } else {
                StringBuilder lvlSql = new StringBuilder("""
                        SELECT b.LevelId, b.Name AS LevelName, b.ApproxElo,
                               SUM(CASE WHEN g.PlayerOutcome = 'WIN'  THEN 1 ELSE 0 END) AS Wins,
                               SUM(CASE WHEN g.PlayerOutcome = 'DRAW' THEN 1 ELSE 0 END) AS Draws,
                               SUM(CASE WHEN g.PlayerOutcome = 'LOSS' THEN 1 ELSE 0 END) AS Losses
                        FROM dbo.Games g
                        INNER JOIN dbo.BotLevels b ON b.LevelId = g.LevelId
                        WHERE g.PlayerId = ? AND g.PlayerOutcome IN ('WIN','DRAW','LOSS')
                        """);
                if (levelFilter != null && levelFilter >= 0) {
                    lvlSql.append(" AND g.LevelId = ? ");
                }
                if (since != null) {
                    lvlSql.append(" AND g.StartedAt >= ? ");
                }
                lvlSql.append(" GROUP BY b.LevelId, b.Name, b.ApproxElo ORDER BY b.LevelId ASC");
                try (PreparedStatement ps = conn.prepareStatement(lvlSql.toString())) {
                    bindFilters(ps, playerId, levelFilter, since);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            byLevel.add(new StatsDashboardData.LevelWinRateRow(
                                    rs.getInt("LevelId"),
                                    rs.getString("LevelName"),
                                    rs.getInt("ApproxElo"),
                                    rs.getInt("Wins"),
                                    rs.getInt("Draws"),
                                    rs.getInt("Losses")
                            ));
                        }
                    }
                }
            }

            // 3. Xu hướng Accuracy theo thời gian (từ VIEW vw_AccuracyTrend)
            List<StatsDashboardData.AccuracyPoint> trend = new ArrayList<>();
            StringBuilder trendSql = new StringBuilder("""
                    SELECT GameId, LevelName, StartedAt, PlayerOutcome, PlayerAccuracy
                    FROM dbo.vw_AccuracyTrend
                    WHERE PlayerId = ?
                    """);
            if (!includeLevelZeroInTotals) {
                trendSql.append(" AND LevelId > 0 ");
            }
            if (levelFilter != null && levelFilter >= 0) {
                trendSql.append(" AND LevelId = ? ");
            }
            if (since != null) {
                trendSql.append(" AND StartedAt >= ? ");
            }
            trendSql.append(" ORDER BY StartedAt ASC, GameId ASC");

            try (PreparedStatement ps = conn.prepareStatement(trendSql.toString())) {
                bindFilters(ps, playerId, levelFilter, since);
                try (ResultSet rs = ps.executeQuery()) {
                    int idx = 1;
                    while (rs.next()) {
                        Timestamp ts = rs.getTimestamp("StartedAt");
                        trend.add(new StatsDashboardData.AccuracyPoint(
                                rs.getLong("GameId"),
                                idx++,
                                ts != null ? ts.toLocalDateTime() : LocalDateTime.now(),
                                rs.getString("LevelName"),
                                rs.getString("PlayerOutcome"),
                                rs.getDouble("PlayerAccuracy")
                        ));
                    }
                }
            }

            // 4. Phân bố kiểu kết thúc ván (PieChart)
            Map<String, Integer> termDist = new LinkedHashMap<>();
            String termSql = "SELECT ISNULL(g.Termination, 'OTHER') AS Term, COUNT(*) AS Cnt FROM dbo.Games g "
                    + filterClause + " GROUP BY g.Termination ORDER BY Cnt DESC";
            try (PreparedStatement ps = conn.prepareStatement(termSql)) {
                bindFilters(ps, playerId, levelFilter, since);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        termDist.put(rs.getString("Term"), rs.getInt("Cnt"));
                    }
                }
            }

            InsightGenerator.AggregateSnapshot snapshot = new InsightGenerator.AggregateSnapshot(
                    totalGames, wins, draws, losses,
                    whiteGames, whiteWins, blackGames, blackWins,
                    castledRatePct, avgCastleMove,
                    avgChecksGiven, avgChecksReceived,
                    queenLostRatePct, queenLostInLossesPct, queenTradedRatePct,
                    analyzedGames, avgAccuracy, avgBlunders, avgMistakes, avgFirstBlunderPly
            );

            List<String> insights = InsightGenerator.generateInsights(snapshot);

            return new StatsDashboardData(
                    totalGames, wins, draws, losses,
                    whiteGames, whiteWins, whiteDraws, whiteLosses,
                    blackGames, blackWins, blackDraws, blackLosses,
                    castledRatePct, kingCastles, queenCastles, avgCastleMove,
                    avgChecksGiven, avgChecksReceived,
                    queenLostRatePct, queenLostInLossesPct, queenTradedRatePct,
                    analyzedGames, avgAccuracy, avgBlunders, avgMistakes, avgFirstBlunderPly,
                    byLevel, trend, termDist, insights
            );
        }
    }

    private static void bindFilters(PreparedStatement ps, int playerId, Integer levelFilter, LocalDateTime since) throws SQLException {
        int idx = 1;
        ps.setInt(idx++, playerId);
        if (levelFilter != null && levelFilter >= 0) {
            ps.setInt(idx++, levelFilter);
        }
        if (since != null) {
            ps.setTimestamp(idx, Timestamp.valueOf(since));
        }
    }
}
