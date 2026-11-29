package com.tiqi.tiqichess.data;

import com.tiqi.tiqichess.engine.BotLevel;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Đọc danh sách cấu hình độ khó Bot từ bảng {@code BotLevels} (tự động fallback về preset mặc định nếu offline DB).
 */
public final class BotLevelRepository {

    public List<BotLevel> findAll() {
        String sql = """
                SELECT LevelId, Name, ApproxElo, EngineOptions, MoveTimeMs, DepthLimit
                FROM dbo.BotLevels
                ORDER BY LevelId ASC
                """;
        List<BotLevel> levels = new ArrayList<>();
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                levels.add(new BotLevel(
                        rs.getInt("LevelId"),
                        rs.getString("Name"),
                        rs.getInt("ApproxElo"),
                        rs.getString("EngineOptions"),
                        rs.getInt("MoveTimeMs"),
                        rs.getInt("DepthLimit")
                ));
            }
        } catch (SQLException ignored) {
            return BotLevel.defaults();
        }
        return levels.isEmpty() ? BotLevel.defaults() : levels;
    }
}
