package com.tiqi.tiqichess.data;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Quản lý kết nối JDBC tới MS SQL Server dựa trên file cấu hình {@code /db.properties}.
 */
public final class DbConnection {
    private DbConnection() {
    }

    public static Connection getConnection() throws SQLException {
        Properties props = new Properties();
        try (InputStream in = DbConnection.class.getResourceAsStream("/db.properties")) {
            if (in == null) {
                throw new IllegalStateException("Không tìm thấy file cấu hình /db.properties");
            }
            props.load(in);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Không thể đọc /db.properties", e);
        }
        return DriverManager.getConnection(
                props.getProperty("db.url"),
                props.getProperty("db.user"),
                props.getProperty("db.password")
        );
    }

    public static void main(String[] args) throws Exception {
        try (Connection conn = getConnection();
             var rs = conn.createStatement().executeQuery("SELECT DB_NAME(), @@VERSION")) {
            if (rs.next()) {
                System.out.println("Kết nối thành công tới DB: " + rs.getString(1));
                System.out.println(rs.getString(2));
            }
        }
    }
}
