package com.tiqi.tiqichess.data;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Truy cập bảng {@code Players} (quản lý hồ sơ người chơi local).
 */
public final class PlayerRepository {

    public List<PlayerProfile> findAll() throws SQLException {
        String sql = "SELECT PlayerId, DisplayName, CreatedAt FROM dbo.Players ORDER BY PlayerId ASC";
        List<PlayerProfile> list = new ArrayList<>();
        try (Connection conn = DbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Timestamp ts = rs.getTimestamp("CreatedAt");
                list.add(new PlayerProfile(
                        rs.getInt("PlayerId"),
                        rs.getString("DisplayName"),
                        ts != null ? ts.toLocalDateTime() : LocalDateTime.now()
                ));
            }
        }
        return list;
    }

    public PlayerProfile createOrGet(String displayName) throws SQLException {
        String cleaned = displayName == null ? "" : displayName.trim();
        if (cleaned.isEmpty()) {
            throw new IllegalArgumentException("Tên hồ sơ không được để trống");
        }

        String findSql = "SELECT PlayerId, DisplayName, CreatedAt FROM dbo.Players WHERE DisplayName = ?";
        try (Connection conn = DbConnection.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(findSql)) {
                ps.setNString(1, cleaned);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Timestamp ts = rs.getTimestamp("CreatedAt");
                        return new PlayerProfile(
                                rs.getInt("PlayerId"),
                                rs.getString("DisplayName"),
                                ts != null ? ts.toLocalDateTime() : LocalDateTime.now()
                        );
                    }
                }
            }

            String insertSql = "INSERT INTO dbo.Players (DisplayName) VALUES (?)";
            try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setNString(1, cleaned);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        return new PlayerProfile(keys.getInt(1), cleaned, LocalDateTime.now());
                    }
                }
            }
        }
        throw new SQLException("Không thể tạo hồ sơ mới: " + cleaned);
    }
}
