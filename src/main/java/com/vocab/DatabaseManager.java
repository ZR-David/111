package com.vocab;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {
    private static final String DB_HOST = getenvOrDefault("MYSQL_HOST", "127.0.0.1");
    private static final String DB_PORT = getenvOrDefault("MYSQL_PORT", "3306");
    private static final String DB_NAME = getenvOrDefault("MYSQL_DB", "word_system");
    private static final String DB_USER = getenvOrDefault("MYSQL_USER", "root");
    private static final String DB_PASSWORD = getenvOrDefault("MYSQL_PASSWORD", "");
    private static final String SERVER_URL = "jdbc:mysql://" + DB_HOST + ":" + DB_PORT +
            "/?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai";
    private static final String DB_URL = "jdbc:mysql://" + DB_HOST + ":" + DB_PORT + "/" + DB_NAME +
            "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai";

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("未找到MySQL JDBC驱动，请检查类路径", e);
        }
    }

    private static String getenvOrDefault(String key, String defaultValue) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? defaultValue : v;
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
    }

    public void initialize() {
        createDatabaseIfNotExists();
        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                        id INT PRIMARY KEY AUTO_INCREMENT,
                        username VARCHAR(64) NOT NULL UNIQUE,
                        password VARCHAR(128) NOT NULL,
                        created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                    );
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS wordbooks (
                        id INT PRIMARY KEY AUTO_INCREMENT,
                        name VARCHAR(64) NOT NULL UNIQUE,
                        description VARCHAR(255),
                        created_at DATETIME DEFAULT CURRENT_TIMESTAMP
                    );
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS words (
                        id INT PRIMARY KEY AUTO_INCREMENT,
                        wordbook_id INT NOT NULL,
                        word VARCHAR(128) NOT NULL,
                        pos VARCHAR(64),
                        cn_meaning TEXT,
                        en_meaning TEXT,
                        example TEXT,
                        FOREIGN KEY (wordbook_id) REFERENCES wordbooks(id)
                            ON DELETE CASCADE,
                        UNIQUE KEY uq_wordbook_word (wordbook_id, word)
                    );
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS plans (
                        id INT PRIMARY KEY AUTO_INCREMENT,
                        user_id INT NOT NULL,
                        wordbook_id INT NOT NULL,
                        name VARCHAR(128) NOT NULL,
                        total_days INT NOT NULL,
                        daily_target INT NOT NULL,
                        created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
                        FOREIGN KEY (user_id) REFERENCES users(id),
                        FOREIGN KEY (wordbook_id) REFERENCES wordbooks(id)
                    );
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS plan_days (
                        id INT PRIMARY KEY AUTO_INCREMENT,
                        plan_id INT NOT NULL,
                        day_index INT NOT NULL,
                        start_word_idx INT NOT NULL,
                        end_word_idx INT NOT NULL,
                        word_count INT NOT NULL,
                        FOREIGN KEY (plan_id) REFERENCES plans(id)
                    );
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS progress (
                        id INT PRIMARY KEY AUTO_INCREMENT,
                        user_id INT NOT NULL,
                        plan_id INT NOT NULL,
                        word_id INT NOT NULL,
                        day_index INT NOT NULL,
                        learned TINYINT DEFAULT 0,
                        reviewed TINYINT DEFAULT 0,
                        learn_time DATETIME,
                        review_time DATETIME,
                        UNIQUE (user_id, plan_id, word_id),
                        FOREIGN KEY (user_id) REFERENCES users(id),
                        FOREIGN KEY (plan_id) REFERENCES plans(id),
                        FOREIGN KEY (word_id) REFERENCES words(id)
                    );
                    """);

            statement.execute("""
                    CREATE TABLE IF NOT EXISTS ui_word_progress (
                        id INT PRIMARY KEY AUTO_INCREMENT,
                        word_id INT NOT NULL UNIQUE,
                        studied_count INT NOT NULL DEFAULT 0,
                        review_due TINYINT NOT NULL DEFAULT 0,
                        is_key_word TINYINT NOT NULL DEFAULT 0,
                        last_result VARCHAR(16),
                        updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                        FOREIGN KEY (word_id) REFERENCES words(id) ON DELETE CASCADE
                    );
                    """);

        } catch (SQLException e) {
            throw new RuntimeException("数据库初始化失败: " + e.getMessage(), e);
        }
    }

    private void createDatabaseIfNotExists() {
        try (Connection connection = DriverManager.getConnection(SERVER_URL, DB_USER, DB_PASSWORD);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE IF NOT EXISTS `" + DB_NAME + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
        } catch (SQLException e) {
            throw new RuntimeException("创建MySQL数据库失败: " + e.getMessage(), e);
        }
    }
}
