package com.tiqi.tiqichess.data;

import com.tiqi.tiqichess.analysis.AnalyzedMove;
import com.tiqi.tiqichess.analysis.GameAnalysisResult;
import com.tiqi.tiqichess.analysis.GameStatsSummary;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.GameResult;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Termination;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Repository JDBC quản lý lưu trữ tức thời từng nước đi, kết thúc ván đấu và cập nhật kết quả phân tích
 * trên các bảng {@code Games}, {@code Moves}, {@code GameStats}.
 */
public final class GameRepository {

    public long createGame(int playerId, int levelId, Color playerColor, String startFen) throws SQLException {
        String sql = """
                INSERT INTO dbo.Games (PlayerId, LevelId, PlayerColor, StartFen, Result, PlayerOutcome, AnalysisStatus)
                VALUES (?, ?, ?, ?, '*', 'IN_PROGRESS', 'NONE')
                """;
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, playerId);
            ps.setInt(2, levelId);
            ps.setString(3, playerColor == Color.WHITE ? "W" : "B");
            ps.setString(4, startFen);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        }
        throw new SQLException("Không nhận được GameId khi tạo ván mới");
    }

    /**
     * Lưu từng nước ngay khi vừa đi (mục 10.1 Spec) để kể cả khi crash cũng không mất biên bản.
     */
    public void insertPlayedMove(long gameId, PlayedMove pm) throws SQLException {
        String sql = """
                INSERT INTO dbo.Moves (
                    GameId, Ply, Side, Uci, San, FenAfter, CapturedPiece,
                    IsCheck, IsMate, CastleSide, IsEnPassant, Promotion, ThinkTimeMs
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String updateCountSql = "UPDATE dbo.Games SET TotalPlies = ? WHERE GameId = ?";
        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setLong(1, gameId);
                    ps.setInt(2, pm.ply());
                    ps.setString(3, pm.side() == Color.WHITE ? "W" : "B");
                    ps.setString(4, pm.uci());
                    ps.setString(5, pm.san());
                    ps.setString(6, pm.fenAfter());
                    setNullableChar(ps, 7, pm.capturedPieceSymbol());
                    ps.setBoolean(8, pm.check());
                    ps.setBoolean(9, pm.mate());
                    setNullableChar(ps, 10, pm.castleSide());
                    ps.setBoolean(11, pm.enPassant());
                    setNullableChar(ps, 12, pm.promotionChar());
                    ps.setInt(13, pm.thinkTimeMs());
                    ps.executeUpdate();
                }
                try (PreparedStatement ups = conn.prepareStatement(updateCountSql)) {
                    ups.setInt(1, pm.ply());
                    ups.setLong(2, gameId);
                    ups.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    /**
     * Xóa các nửa nước đi có {@code Ply > remainingPlies} khi người chơi bấm Lùi 1 bước (Undo),
     * đồng thời mở lại trạng thái {@code IN_PROGRESS} nếu ván vừa chạm điều kiện kết thúc do nước đi trước đó.
     */
    public void rollbackMovesAfterPly(long gameId, int remainingPlies) throws SQLException {
        String deleteMovesSql = "DELETE FROM dbo.Moves WHERE GameId = ? AND Ply > ?";
        String deleteStatsSql = "DELETE FROM dbo.GameStats WHERE GameId = ?";
        String reopenGameSql = """
                UPDATE dbo.Games
                SET TotalPlies = ?,
                    Result = '*',
                    Termination = NULL,
                    PlayerOutcome = 'IN_PROGRESS',
                    EndedAt = NULL,
                    Pgn = NULL,
                    PlayerAccuracy = NULL,
                    BotAccuracy = NULL,
                    AnalysisStatus = 'NONE'
                WHERE GameId = ?
                """;
        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement delMoves = conn.prepareStatement(deleteMovesSql)) {
                    delMoves.setLong(1, gameId);
                    delMoves.setInt(2, remainingPlies);
                    delMoves.executeUpdate();
                }
                try (PreparedStatement delStats = conn.prepareStatement(deleteStatsSql)) {
                    delStats.setLong(1, gameId);
                    delStats.executeUpdate();
                }
                try (PreparedStatement updGame = conn.prepareStatement(reopenGameSql)) {
                    updGame.setInt(1, remainingPlies);
                    updGame.setLong(2, gameId);
                    updGame.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    /**
     * Hoàn tất ván đấu trong một transaction: cập nhật {@code Games} và ghi bảng tóm tắt {@code GameStats}.
     */
    public void finishGame(
            long gameId,
            Color playerColor,
            GameResult result,
            Termination termination,
            int totalPlies,
            String pgn,
            GameStatsSummary stats
    ) throws SQLException {
        String updateGameSql = """
                UPDATE dbo.Games
                SET Result = ?,
                    Termination = ?,
                    PlayerOutcome = ?,
                    EndedAt = SYSDATETIME(),
                    TotalPlies = ?,
                    Pgn = ?
                WHERE GameId = ?
                """;

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(updateGameSql)) {
                    ps.setString(1, result.getPgnToken());
                    ps.setString(2, termination != null ? termination.name() : null);
                    ps.setString(3, result.toPlayerOutcome(playerColor, termination));
                    ps.setInt(4, totalPlies);
                    ps.setNString(5, pgn);
                    ps.setLong(6, gameId);
                    ps.executeUpdate();
                }
                upsertGameStats(conn, gameId, stats);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    /**
     * Lưu kết quả phân tích kiểu Chess.com cho toàn bộ nước đi, cập nhật Accuracy vào {@code Games}
     * và số lượng Blunder/Mistake/Inaccuracy vào {@code GameStats} trong một transaction.
     */
    public void saveAnalysis(
            long gameId,
            Color playerColor,
            GameAnalysisResult analysis,
            GameStatsSummary updatedStats
    ) throws SQLException {
        String updateMoveSql = """
                UPDATE dbo.Moves
                SET EvalBeforeCp = ?,
                    EvalAfterCp = ?,
                    MateIn = ?,
                    BestMoveUci = ?,
                    WinPctLoss = ?,
                    Classification = ?
                WHERE GameId = ? AND Ply = ?
                """;
        String updateGameSql = """
                UPDATE dbo.Games
                SET PlayerAccuracy = ?,
                    BotAccuracy = ?,
                    AnalysisStatus = 'DONE'
                WHERE GameId = ?
                """;

        double playerAcc = analysis.accuracyFor(playerColor);
        double botAcc = analysis.accuracyFor(playerColor.opposite());

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(updateMoveSql)) {
                    for (AnalyzedMove am : analysis.analyzedMoves()) {
                        ps.setInt(1, am.evalBeforeWhiteCp());
                        ps.setInt(2, am.evalAfterWhiteCp());
                        setNullableInt(ps, 3, am.whiteMateInAfter());
                        ps.setString(4, am.bestMoveUci());
                        ps.setBigDecimal(5, BigDecimal.valueOf(am.winPctLoss()).setScale(2, RoundingMode.HALF_UP));
                        ps.setString(6, am.classification() != null ? am.classification().name() : null);
                        ps.setLong(7, gameId);
                        ps.setInt(8, am.playedMove().ply());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }

                try (PreparedStatement gps = conn.prepareStatement(updateGameSql)) {
                    gps.setBigDecimal(1, BigDecimal.valueOf(playerAcc).setScale(2, RoundingMode.HALF_UP));
                    gps.setBigDecimal(2, BigDecimal.valueOf(botAcc).setScale(2, RoundingMode.HALF_UP));
                    gps.setLong(3, gameId);
                    gps.executeUpdate();
                }

                upsertGameStats(conn, gameId, updatedStats);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void upsertGameStats(Connection conn, long gameId, GameStatsSummary s) throws SQLException {
        String sql = """
                MERGE dbo.GameStats AS target
                USING (SELECT ? AS GameId) AS src
                ON target.GameId = src.GameId
                WHEN MATCHED THEN
                    UPDATE SET
                        ChecksGiven = ?, ChecksReceived = ?, CapturesMade = ?, PiecesLost = ?,
                        QueenLost = ?, QueenLostPly = ?, QueenTraded = ?,
                        CastleSide = ?, CastlePly = ?, Promotions = ?,
                        Blunders = ?, Mistakes = ?, Inaccuracies = ?, FirstBlunderPly = ?
                WHEN NOT MATCHED THEN
                    INSERT (
                        GameId, ChecksGiven, ChecksReceived, CapturesMade, PiecesLost,
                        QueenLost, QueenLostPly, QueenTraded, CastleSide, CastlePly, Promotions,
                        Blunders, Mistakes, Inaccuracies, FirstBlunderPly
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?);
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int idx = 1;
            ps.setLong(idx++, gameId);

            // UPDATE params
            idx = bindStatsColumns(ps, idx, s);

            // INSERT params
            ps.setLong(idx++, gameId);
            bindStatsColumns(ps, idx, s);

            ps.executeUpdate();
        }
    }

    private int bindStatsColumns(PreparedStatement ps, int idx, GameStatsSummary s) throws SQLException {
        ps.setInt(idx++, s.checksGiven());
        ps.setInt(idx++, s.checksReceived());
        ps.setInt(idx++, s.capturesMade());
        ps.setInt(idx++, s.piecesLost());
        ps.setBoolean(idx++, s.queenLost());
        setNullableInt(ps, idx++, s.queenLostPly());
        ps.setBoolean(idx++, s.queenTraded());
        setNullableChar(ps, idx++, s.castleSide());
        setNullableInt(ps, idx++, s.castlePly());
        ps.setInt(idx++, s.promotions());
        ps.setInt(idx++, s.blunders());
        ps.setInt(idx++, s.mistakes());
        ps.setInt(idx++, s.inaccuracies());
        setNullableInt(ps, idx++, s.firstBlunderPly());
        return idx;
    }

    public List<GameSummaryRecord> findGames(int playerId, Integer levelIdFilter, String outcomeFilter) throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT g.GameId, g.PlayerId, p.DisplayName, g.LevelId, b.Name AS LevelName,
                       g.PlayerColor, g.StartFen, g.Result, g.Termination, g.PlayerOutcome,
                       g.StartedAt, g.EndedAt, g.TotalPlies, g.Pgn,
                       g.PlayerAccuracy, g.BotAccuracy, g.AnalysisStatus
                FROM dbo.Games g
                INNER JOIN dbo.Players p ON p.PlayerId = g.PlayerId
                INNER JOIN dbo.BotLevels b ON b.LevelId = g.LevelId
                WHERE g.PlayerId = ?
                  AND g.PlayerOutcome <> 'IN_PROGRESS'
                """);
        if (levelIdFilter != null && levelIdFilter >= 0) {
            sql.append(" AND g.LevelId = ?");
        }
        if (outcomeFilter != null && !outcomeFilter.isBlank() && !"ALL".equalsIgnoreCase(outcomeFilter)) {
            sql.append(" AND g.PlayerOutcome = ?");
        }
        sql.append(" ORDER BY g.StartedAt DESC, g.GameId DESC");

        List<GameSummaryRecord> results = new ArrayList<>();
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            ps.setInt(idx++, playerId);
            if (levelIdFilter != null && levelIdFilter >= 0) {
                ps.setInt(idx++, levelIdFilter);
            }
            if (outcomeFilter != null && !outcomeFilter.isBlank() && !"ALL".equalsIgnoreCase(outcomeFilter)) {
                ps.setString(idx, outcomeFilter.trim().toUpperCase());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapSummaryRow(rs));
                }
            }
        }
        return results;
    }

    public Optional<GameSummaryRecord> findGameById(long gameId) throws SQLException {
        String sql = """
                SELECT g.GameId, g.PlayerId, p.DisplayName, g.LevelId, b.Name AS LevelName,
                       g.PlayerColor, g.StartFen, g.Result, g.Termination, g.PlayerOutcome,
                       g.StartedAt, g.EndedAt, g.TotalPlies, g.Pgn,
                       g.PlayerAccuracy, g.BotAccuracy, g.AnalysisStatus
                FROM dbo.Games g
                INNER JOIN dbo.Players p ON p.PlayerId = g.PlayerId
                INNER JOIN dbo.BotLevels b ON b.LevelId = g.LevelId
                WHERE g.GameId = ?
                """;
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapSummaryRow(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<StoredMoveRow> findMovesByGameId(long gameId) throws SQLException {
        String sql = """
                SELECT GameId, Ply, Side, Uci, San, FenAfter, CapturedPiece,
                       IsCheck, IsMate, CastleSide, IsEnPassant, Promotion, ThinkTimeMs,
                       EvalBeforeCp, EvalAfterCp, MateIn, BestMoveUci, WinPctLoss, Classification
                FROM dbo.Moves
                WHERE GameId = ?
                ORDER BY Ply ASC
                """;
        List<StoredMoveRow> rows = new ArrayList<>();
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, gameId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new StoredMoveRow(
                            rs.getLong("GameId"),
                            rs.getInt("Ply"),
                            rs.getString("Side").charAt(0),
                            rs.getString("Uci"),
                            rs.getString("San"),
                            rs.getString("FenAfter"),
                            getNullableChar(rs, "CapturedPiece"),
                            rs.getBoolean("IsCheck"),
                            rs.getBoolean("IsMate"),
                            getNullableChar(rs, "CastleSide"),
                            rs.getBoolean("IsEnPassant"),
                            getNullableChar(rs, "Promotion"),
                            rs.getInt("ThinkTimeMs"),
                            getNullableInt(rs, "EvalBeforeCp"),
                            getNullableInt(rs, "EvalAfterCp"),
                            getNullableInt(rs, "MateIn"),
                            rs.getString("BestMoveUci"),
                            getNullableDouble(rs, "WinPctLoss"),
                            rs.getString("Classification")
                    ));
                }
            }
        }
        return rows;
    }

    private static GameSummaryRecord mapSummaryRow(ResultSet rs) throws SQLException {
        Timestamp startTs = rs.getTimestamp("StartedAt");
        Timestamp endTs = rs.getTimestamp("EndedAt");
        String colorStr = rs.getString("PlayerColor");
        Color playerColor = "B".equalsIgnoreCase(colorStr != null ? colorStr.trim() : "W") ? Color.BLACK : Color.WHITE;
        return new GameSummaryRecord(
                rs.getLong("GameId"),
                rs.getInt("PlayerId"),
                rs.getString("DisplayName"),
                rs.getInt("LevelId"),
                rs.getString("LevelName"),
                playerColor,
                rs.getString("StartFen"),
                rs.getString("Result"),
                rs.getString("Termination"),
                rs.getString("PlayerOutcome"),
                startTs != null ? startTs.toLocalDateTime() : null,
                endTs != null ? endTs.toLocalDateTime() : null,
                rs.getInt("TotalPlies"),
                rs.getString("Pgn"),
                getNullableDouble(rs, "PlayerAccuracy"),
                getNullableDouble(rs, "BotAccuracy"),
                rs.getString("AnalysisStatus")
        );
    }

    private static void setNullableChar(PreparedStatement ps, int index, Character ch) throws SQLException {
        if (ch == null) {
            ps.setNull(index, Types.CHAR);
        } else {
            ps.setString(index, String.valueOf(ch));
        }
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer val) throws SQLException {
        if (val == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, val);
        }
    }

    private static Character getNullableChar(ResultSet rs, String col) throws SQLException {
        String s = rs.getString(col);
        return (s == null || s.isBlank()) ? null : s.trim().charAt(0);
    }

    private static Integer getNullableInt(ResultSet rs, String col) throws SQLException {
        int val = rs.getInt(col);
        return rs.wasNull() ? null : val;
    }

    private static Double getNullableDouble(ResultSet rs, String col) throws SQLException {
        BigDecimal bd = rs.getBigDecimal(col);
        return bd == null ? null : bd.doubleValue();
    }
}
