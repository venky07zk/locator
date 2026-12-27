package org.example;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;

public class MatchRepository {
    private static final String JDBC_URL = System.getenv().getOrDefault(
            "JDBC_URL",
            "jdbc:mysql://localhost:3306/locator_db?serverTimezone=UTC"
    );
    private static final String DB_USER =
            System.getenv().getOrDefault("MYSQL_USER", "root");
    private static final String DB_PASS =
            System.getenv().getOrDefault("MYSQL_PASSWORD", "");

    public static void saveMatch(String username, String partnerName, PythagoreanMatcher.MatchResult res)
            throws Exception {
        String sql = """
                INSERT INTO match_records(
                    username, partner_name, user_pythagorean, partner_pythagorean, match_percent
                ) VALUES(?, ?, ?, ?, ?)
                """;
        try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS);
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, partnerName);
            ps.setInt(3, res.userNumber());
            ps.setInt(4, res.partnerNumber());
            ps.setInt(5, res.matchPercent());
            ps.executeUpdate();
        }
    }
}