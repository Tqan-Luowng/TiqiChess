package com.tiqi.tiqichess.data;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Tự động khởi tạo cấu trúc bảng & VIEW từ {@code /db/schema.sql} khi ứng dụng mở,
 * đồng thời đánh dấu các ván bị treo do crash ở lần chạy trước thành {@code ABANDONED} (mục 6.2b & 10.3 Spec).
 */
public final class DatabaseInitializer {
    private static final Pattern GO_BATCH_SPLIT = Pattern.compile("(?m)^\\s*GO\\s*$", Pattern.CASE_INSENSITIVE);

    private DatabaseInitializer() {
    }

    public record InitStatus(boolean connected, String message) {
    }

    public static InitStatus initialize() {
        String script;
        try (InputStream in = DatabaseInitializer.class.getResourceAsStream("/db/schema.sql")) {
            if (in == null) {
                return new InitStatus(false, "Không tìm thấy /db/schema.sql trong resources");
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                script = reader.lines().collect(Collectors.joining("\n"));
            }
        } catch (Exception e) {
            return new InitStatus(false, "Lỗi đọc schema.sql: " + e.getMessage());
        }

        try (Connection conn = DbConnection.getConnection()) {
            conn.setAutoCommit(true);
            String[] batches = GO_BATCH_SPLIT.split(script);
            try (Statement stmt = conn.createStatement()) {
                for (String batch : batches) {
                    String sql = batch.trim();
                    if (!sql.isEmpty()) {
                        stmt.execute(sql);
                    }
                }
                // Đánh dấu tự động các ván còn sót trạng thái IN_PROGRESS từ phiên bị crash trước đó
                int abandoned = stmt.executeUpdate("""
                        UPDATE dbo.Games
                        SET Termination = 'ABANDONED',
                            PlayerOutcome = 'ABANDONED',
                            EndedAt = COALESCE(EndedAt, SYSDATETIME())
                        WHERE PlayerOutcome = 'IN_PROGRESS' OR Termination IS NULL
                        """);
                String suffix = abandoned > 0 ? " (đã dọn " + abandoned + " ván bỏ dở)" : "";
                return new InitStatus(true, "Đã kết nối SQL Server" + suffix);
            }
        } catch (Exception e) {
            return new InitStatus(false, "Không kết nối được SQL Server: " + e.getMessage());
        }
    }
}
