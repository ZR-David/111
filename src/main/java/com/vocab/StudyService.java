package com.vocab;

import java.sql.*;
import java.util.*;

public class StudyService {
    private final DatabaseManager databaseManager;
    private final Scanner scanner;

    public StudyService(DatabaseManager databaseManager, Scanner scanner) {
        this.databaseManager = databaseManager;
        this.scanner = scanner;
    }

    public void memorizeDay(int userId, int planId, int dayIndex) {
        List<WordItem> words = queryWords(userId, planId, dayIndex, false);
        if (words.isEmpty()) {
            System.out.println("今日无待背诵单词。\n");
            return;
        }

        for (WordItem target : words) {
            boolean firstPass = multipleChoice(target, words);
            boolean secondPass = false;
            if (firstPass) {
                secondPass = spelling(target);
            }

            if (firstPass && secondPass) {
                markLearned(userId, planId, target.wordId);
                System.out.println("✅ 完成单词: " + target.word + "\n");
            } else {
                System.out.println("❌ 本次未通过: " + target.word + "（稍后可继续）\n");
            }
        }
    }

    public void reviewDay(int userId, int planId, int dayIndex) {
        List<WordItem> words = queryWords(userId, planId, dayIndex, true);
        if (words.isEmpty()) {
            System.out.println("今日无待复习单词。\n");
            return;
        }

        for (WordItem target : words) {
            boolean firstPass = multipleChoice(target, words);
            boolean secondPass = false;
            if (firstPass) {
                secondPass = spelling(target);
            }

            if (firstPass && secondPass) {
                markReviewed(userId, planId, target.wordId);
                System.out.println("🔁 完成复习: " + target.word + "\n");
            } else {
                System.out.println("❌ 复习未通过: " + target.word + "\n");
            }
        }
    }

    public void printPlanProgress(int userId, int planId) {
        String sql = """
                SELECT
                  SUM(CASE WHEN learned = 1 THEN 1 ELSE 0 END) AS learned_count,
                  SUM(CASE WHEN reviewed = 1 THEN 1 ELSE 0 END) AS reviewed_count,
                  COUNT(*) AS total_count
                FROM progress
                WHERE user_id = ? AND plan_id = ?
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            statement.setInt(2, planId);
            ResultSet rs = statement.executeQuery();
            if (rs.next()) {
                int learned = rs.getInt("learned_count");
                int reviewed = rs.getInt("reviewed_count");
                int total = rs.getInt("total_count");
                System.out.println("进度: 已背 " + learned + "/" + total + "，已复习 " + reviewed + "/" + total);
            }
        } catch (SQLException e) {
            throw new RuntimeException("查询进度失败: " + e.getMessage(), e);
        }
    }

    private boolean multipleChoice(WordItem target, List<WordItem> scope) {
        List<String> options = buildOptions(target, scope);
        Collections.shuffle(options);

        System.out.println("释义选择: " + target.cnMeaning);
        for (int i = 0; i < options.size(); i++) {
            System.out.println((i + 1) + ") " + options.get(i));
        }
        System.out.print("请选择正确单词(1-4): ");
        String input = scanner.nextLine().trim();
        if (!input.matches("[1-4]")) {
            return false;
        }
        int idx = Integer.parseInt(input) - 1;
        return options.get(idx).equalsIgnoreCase(target.word);
    }

    private boolean spelling(WordItem target) {
        System.out.print("请根据释义拼写单词（" + target.cnMeaning + "）: ");
        String input = scanner.nextLine().trim();
        return input.equalsIgnoreCase(target.word);
    }

    private List<String> buildOptions(WordItem target, List<WordItem> scope) {
        Set<String> set = new LinkedHashSet<>();
        set.add(target.word);
        Random random = new Random();
        List<WordItem> copy = new ArrayList<>(scope);
        while (set.size() < 4 && !copy.isEmpty()) {
            WordItem item = copy.get(random.nextInt(copy.size()));
            set.add(item.word);
        }

        if (set.size() < 4) {
            // 防止当天词量太小，从全词库补齐
            String sql = "SELECT word FROM words ORDER BY RAND() LIMIT 10";
            try (Connection connection = databaseManager.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet rs = statement.executeQuery()) {
                while (rs.next() && set.size() < 4) {
                    set.add(rs.getString("word"));
                }
            } catch (SQLException ignored) {
            }
        }
        return new ArrayList<>(set).subList(0, Math.min(4, set.size()));
    }

    private List<WordItem> queryWords(int userId, int planId, int dayIndex, boolean reviewMode) {
        String sql = reviewMode
                ? """
                  SELECT w.id, w.word, w.cn_meaning
                  FROM progress p
                  JOIN words w ON p.word_id = w.id
                  WHERE p.user_id = ? AND p.plan_id = ? AND p.day_index = ?
                    AND p.learned = 1 AND p.reviewed = 0
                  ORDER BY w.id
                  """
                : """
                  SELECT w.id, w.word, w.cn_meaning
                  FROM progress p
                  JOIN words w ON p.word_id = w.id
                  WHERE p.user_id = ? AND p.plan_id = ? AND p.day_index = ?
                    AND p.learned = 0
                  ORDER BY w.id
                  """;

        List<WordItem> list = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            statement.setInt(2, planId);
            statement.setInt(3, dayIndex);
            ResultSet rs = statement.executeQuery();
            while (rs.next()) {
                list.add(new WordItem(
                        rs.getInt("id"),
                        rs.getString("word"),
                        rs.getString("cn_meaning")
                ));
            }
        } catch (SQLException e) {
            throw new RuntimeException("查询单词失败: " + e.getMessage(), e);
        }
        return list;
    }

    private void markLearned(int userId, int planId, int wordId) {
        String sql = """
                UPDATE progress
                SET learned = 1, learn_time = CURRENT_TIMESTAMP
                WHERE user_id = ? AND plan_id = ? AND word_id = ?
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            statement.setInt(2, planId);
            statement.setInt(3, wordId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("更新背诵状态失败: " + e.getMessage(), e);
        }
    }

    private void markReviewed(int userId, int planId, int wordId) {
        String sql = """
                UPDATE progress
                SET reviewed = 1, review_time = CURRENT_TIMESTAMP
                WHERE user_id = ? AND plan_id = ? AND word_id = ?
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            statement.setInt(2, planId);
            statement.setInt(3, wordId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("更新复习状态失败: " + e.getMessage(), e);
        }
    }

    private static class WordItem {
        private final int wordId;
        private final String word;
        private final String cnMeaning;

        private WordItem(int wordId, String word, String cnMeaning) {
            this.wordId = wordId;
            this.word = word;
            this.cnMeaning = cnMeaning;
        }
    }
}
