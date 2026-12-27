package org.example;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HexFormat;

public class UserRepository {
    private static final String JDBC_URL =
            "jdbc:mysql://localhost:3306/locator_db?serverTimezone=UTC";
    private static final String DB_USER =
            System.getenv().getOrDefault("MYSQL_USER", "root");
    private static final String DB_PASS =
            System.getenv().getOrDefault("MYSQL_PASSWORD", "");

    public static void init() throws SQLException {
        String sql = """
                CREATE TABLE IF NOT EXISTS users (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    username VARCHAR(100) NOT NULL UNIQUE,
                    email VARCHAR(255) NOT NULL UNIQUE,
                    password_hash VARCHAR(255) NOT NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """;
        try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS);
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }
    }

    public static long registerUser(String username, String email, String rawPassword) throws Exception {
        String hash = hashPassword(rawPassword);
        String sql = "INSERT INTO users(username, email, password_hash) VALUES(?, ?, ?)";

        try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, email);
            ps.setString(3, hash);
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1L;
            }
        }
    }

    public static boolean verifyUser(String email, String rawPassword) throws Exception {
        String sql = "SELECT password_hash FROM users WHERE email = ?";
        try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return false;
                }
                return MessageDigest.isEqual(
                        rs.getString("password_hash").getBytes(StandardCharsets.UTF_8),
                        hashPassword(rawPassword).getBytes(StandardCharsets.UTF_8)
                );
            }
        }
    }

    private static String hashPassword(String raw) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }
}