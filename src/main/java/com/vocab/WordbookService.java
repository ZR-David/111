package com.vocab;

import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;

import java.io.FileReader;
import java.io.IOException;
import java.sql.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class WordbookService {
    private final DatabaseManager databaseManager;
    private final Random random = new Random();

    public WordbookService(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public int createWordbook(String name, String description) {
        String sql = "INSERT INTO wordbooks(name, description) VALUES(?, ?)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.setString(2, description);
            statement.executeUpdate();
            ResultSet keys = statement.getGeneratedKeys();
            if (keys.next()) {
                return keys.getInt(1);
            }
            throw new RuntimeException("词书创建失败");
        } catch (SQLException e) {
            throw new RuntimeException("词书创建失败: " + e.getMessage(), e);
        }
    }

    public void importFromCsv(int wordbookId, String csvPath) {
        String insertSql = """
            INSERT INTO words(wordbook_id, word, pos, cn_meaning, en_meaning, example)
            VALUES(?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
              pos = VALUES(pos),
              cn_meaning = VALUES(cn_meaning),
              en_meaning = VALUES(en_meaning),
              example = VALUES(example)
            """;

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(insertSql);
             CSVReader reader = new CSVReader(new FileReader(csvPath))) {

            String[] row;
            boolean isHeader = true;
            while ((row = reader.readNext()) != null) {
                if (isHeader) {
                    isHeader = false;
                    continue;
                }
                if (row.length < 5) {
                    continue;
                }
                statement.setInt(1, wordbookId);
                statement.setString(2, row[0]);
                statement.setString(3, row[1]);
                statement.setString(4, row[2]);
                statement.setString(5, row[3]);
                statement.setString(6, row[4]);
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException | IOException | CsvValidationException e) {
            throw new RuntimeException("导入词书失败: " + e.getMessage(), e);
        }
    }

    public void importCsvByUiBuckets(String csvPath) {
        int cet4 = ensureWordbook("四级词库", "按UI分隔导入: 四级");
        int cet6 = ensureWordbook("六级词库", "按UI分隔导入: 六级");
        int postgraduate = ensureWordbook("考研词库", "按UI分隔导入: 考研");
        int ielts = ensureWordbook("雅思词库", "按UI分隔导入: 雅思");

        String insertSql = """
                INSERT INTO words(wordbook_id, word, pos, cn_meaning, en_meaning, example)
                VALUES(?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                  pos = VALUES(pos),
                  cn_meaning = VALUES(cn_meaning),
                  en_meaning = VALUES(en_meaning),
                  example = VALUES(example)
                """;

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(insertSql);
             CSVReader reader = new CSVReader(new FileReader(csvPath))) {

            int rowIndex = 0;
            String[] row;
            while ((row = reader.readNext()) != null) {
                if (rowIndex++ == 0) {
                    continue;
                }
                if (row.length < 5) {
                    continue;
                }

                int wordbookId;
                if (rowIndex <= 401) {
                    wordbookId = cet4;
                } else if (rowIndex <= 801) {
                    wordbookId = cet6;
                } else if (rowIndex <= 1201) {
                    wordbookId = postgraduate;
                } else {
                    wordbookId = ielts;
                }

                statement.setInt(1, wordbookId);
                statement.setString(2, row[0]);
                statement.setString(3, row[1]);
                statement.setString(4, row[2]);
                statement.setString(5, row[3]);
                statement.setString(6, row[4]);
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException | IOException | CsvValidationException e) {
            throw new RuntimeException("按UI分隔导入CSV失败: " + e.getMessage(), e);
        }
    }

    public List<String> listWordbooks() {
        List<String> list = new ArrayList<>();
        String sql = "SELECT id, name, description FROM wordbooks ORDER BY id";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                list.add(resultSet.getInt("id") + " | " + resultSet.getString("name") + " | " +
                        (resultSet.getString("description") == null ? "" : resultSet.getString("description")));
            }
        } catch (SQLException e) {
            throw new RuntimeException("查询词书失败: " + e.getMessage(), e);
        }
        return list;
    }

    public Map<String, Integer> listWordbookNameIdMap() {
        String sql = "SELECT id, name FROM wordbooks ORDER BY id";
        Map<String, Integer> result = new LinkedHashMap<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                result.put(rs.getString("name"), rs.getInt("id"));
            }
        } catch (SQLException e) {
            throw new RuntimeException("查询词库失败: " + e.getMessage(), e);
        }
        return result;
    }

    public int countWords(int wordbookId) {
        String sql = "SELECT COUNT(*) FROM words WHERE wordbook_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordbookId);
            ResultSet rs = statement.executeQuery();
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new RuntimeException("统计词数失败: " + e.getMessage(), e);
        }
    }

    public StudyWord fetchNextWord(int wordbookId) {
        String sql = """
                SELECT w.id, w.word, w.pos, w.cn_meaning, w.en_meaning, w.example,
                       COALESCE(p.studied_count, 0) AS studied_count,
                       COALESCE(p.review_due, 0) AS review_due,
                       COALESCE(p.is_key_word, 0) AS is_key_word
                FROM words w
                LEFT JOIN ui_word_progress p ON p.word_id = w.id
                WHERE w.wordbook_id = ?
                ORDER BY COALESCE(p.studied_count, 0), w.id
                LIMIT 1
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordbookId);
            ResultSet rs = statement.executeQuery();
            if (rs.next()) {
                return mapWord(rs);
            }
            return null;
        } catch (SQLException e) {
            throw new RuntimeException("获取学习单词失败: " + e.getMessage(), e);
        }
    }

    public StudyWord fetchRandomReviewWord(int wordbookId) {
        String sql = """
                SELECT w.id, w.word, w.pos, w.cn_meaning, w.en_meaning, w.example,
                       COALESCE(p.studied_count, 0) AS studied_count,
                       COALESCE(p.review_due, 0) AS review_due,
                       COALESCE(p.is_key_word, 0) AS is_key_word
                FROM words w
                LEFT JOIN ui_word_progress p ON p.word_id = w.id
                WHERE w.wordbook_id = ?
                  AND (COALESCE(p.review_due, 0) = 1 OR COALESCE(p.is_key_word, 0) = 1)
                ORDER BY RAND()
                LIMIT 1
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordbookId);
            ResultSet rs = statement.executeQuery();
            if (rs.next()) {
                return mapWord(rs);
            }
            return null;
        } catch (SQLException e) {
            throw new RuntimeException("获取复习单词失败: " + e.getMessage(), e);
        }
    }

    public List<String> buildReviewOptions(int wordbookId, String correctCnMeaning) {
        List<String> options = new ArrayList<>();
        options.add(correctCnMeaning);
        String sql = """
                SELECT cn_meaning
                FROM words
                WHERE wordbook_id = ?
                  AND cn_meaning <> ?
                ORDER BY RAND()
                LIMIT 10
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordbookId);
            statement.setString(2, correctCnMeaning);
            ResultSet rs = statement.executeQuery();
            while (rs.next() && options.size() < 4) {
                String candidate = rs.getString("cn_meaning");
                if (!options.contains(candidate)) {
                    options.add(candidate);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("构建复习选项失败: " + e.getMessage(), e);
        }

        while (options.size() < 4) {
            options.add("(无干扰项)");
        }
        java.util.Collections.shuffle(options, random);
        return options;
    }

    public void markWordResult(int wordId, boolean known, boolean keyWord) {
        String sql = """
                INSERT INTO ui_word_progress(word_id, studied_count, review_due, is_key_word, last_result)
                VALUES(?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                  studied_count = studied_count + 1,
                  review_due = VALUES(review_due),
                  is_key_word = VALUES(is_key_word),
                  last_result = VALUES(last_result)
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordId);
            statement.setInt(2, 1);
            statement.setInt(3, known ? 0 : 1);
            statement.setInt(4, keyWord ? 1 : 0);
            statement.setString(5, known ? "known" : "unknown");
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("更新单词学习状态失败: " + e.getMessage(), e);
        }
    }

    public HomeStats queryHomeStats(int wordbookId, int dailyTarget) {
        String sql = """
                SELECT
                    SUM(CASE WHEN COALESCE(p.studied_count, 0) > 0 THEN 1 ELSE 0 END) AS studied,
                    SUM(CASE WHEN COALESCE(p.review_due, 0) = 1 THEN 1 ELSE 0 END) AS due
                FROM words w
                LEFT JOIN ui_word_progress p ON p.word_id = w.id
                WHERE w.wordbook_id = ?
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordbookId);
            ResultSet rs = statement.executeQuery();
            if (rs.next()) {
                int studied = rs.getInt("studied");
                int due = rs.getInt("due");
                return new HomeStats(Math.min(studied, dailyTarget), dailyTarget, due);
            }
            return new HomeStats(0, dailyTarget, 0);
        } catch (SQLException e) {
            throw new RuntimeException("读取首页状态失败: " + e.getMessage(), e);
        }
    }

    private int ensureWordbook(String name, String description) {
        String select = "SELECT id FROM wordbooks WHERE name = ?";
        String insert = "INSERT INTO wordbooks(name, description) VALUES(?, ?)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement psSelect = connection.prepareStatement(select)) {
            psSelect.setString(1, name);
            ResultSet rs = psSelect.executeQuery();
            if (rs.next()) {
                return rs.getInt("id");
            }
            try (PreparedStatement psInsert = connection.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
                psInsert.setString(1, name);
                psInsert.setString(2, description);
                psInsert.executeUpdate();
                ResultSet keys = psInsert.getGeneratedKeys();
                if (keys.next()) {
                    return keys.getInt(1);
                }
            }
            throw new RuntimeException("创建词库失败: " + name);
        } catch (SQLException e) {
            throw new RuntimeException("确保词库存在失败: " + e.getMessage(), e);
        }
    }

    private StudyWord mapWord(ResultSet rs) throws SQLException {
        return new StudyWord(
                rs.getInt("id"),
                rs.getString("word"),
                rs.getString("pos"),
                rs.getString("cn_meaning"),
                rs.getString("en_meaning"),
                rs.getString("example")
        );
    }

    public record StudyWord(
            int id,
            String word,
            String pos,
            String cnMeaning,
            String enMeaning,
            String example
    ) {
    }

    public record HomeStats(int studiedToday, int dailyTarget, int reviewDue) {
    }
}
