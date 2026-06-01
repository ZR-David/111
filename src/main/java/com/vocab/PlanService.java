package com.vocab;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class PlanService {
    private final DatabaseManager databaseManager;

    public PlanService(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public int createPlanByDays(int userId, int wordbookId, String planName, int totalDays) {
        int totalWords = countWords(wordbookId);
        if (totalWords == 0) {
            throw new RuntimeException("词书无单词，无法创建计划");
        }
        int dailyTarget = (int) Math.ceil((double) totalWords / totalDays);
        return createPlan(userId, wordbookId, planName, totalDays, dailyTarget, totalWords);
    }

    public int createPlanByDailyTarget(int userId, int wordbookId, String planName, int dailyTarget) {
        int totalWords = countWords(wordbookId);
        if (totalWords == 0) {
            throw new RuntimeException("词书无单词，无法创建计划");
        }
        int totalDays = (int) Math.ceil((double) totalWords / dailyTarget);
        return createPlan(userId, wordbookId, planName, totalDays, dailyTarget, totalWords);
    }

    private int createPlan(int userId, int wordbookId, String planName, int totalDays, int dailyTarget, int totalWords) {
        String insertPlan = "INSERT INTO plans(user_id, wordbook_id, name, total_days, daily_target) VALUES(?, ?, ?, ?, ?)";
        String insertPlanDay = "INSERT INTO plan_days(plan_id, day_index, start_word_idx, end_word_idx, word_count) VALUES(?, ?, ?, ?, ?)";
        String insertProgress = "INSERT INTO progress(user_id, plan_id, word_id, day_index) VALUES(?, ?, ?, ?)";

        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                int planId;
                try (PreparedStatement psPlan = connection.prepareStatement(insertPlan, Statement.RETURN_GENERATED_KEYS)) {
                    psPlan.setInt(1, userId);
                    psPlan.setInt(2, wordbookId);
                    psPlan.setString(3, planName);
                    psPlan.setInt(4, totalDays);
                    psPlan.setInt(5, dailyTarget);
                    psPlan.executeUpdate();
                    ResultSet keys = psPlan.getGeneratedKeys();
                    if (!keys.next()) {
                        throw new RuntimeException("计划创建失败");
                    }
                    planId = keys.getInt(1);
                }

                List<Integer> wordIds = getWordIds(connection, wordbookId);

                int base = totalWords / totalDays;
                int remain = totalWords % totalDays;
                int start = 0;

                try (PreparedStatement psDay = connection.prepareStatement(insertPlanDay);
                     PreparedStatement psProgress = connection.prepareStatement(insertProgress)) {

                    for (int day = 1; day <= totalDays; day++) {
                        int count = base + (day <= remain ? 1 : 0);
                        if (count <= 0) {
                            count = 0;
                        }
                        int end = start + count - 1;

                        psDay.setInt(1, planId);
                        psDay.setInt(2, day);
                        psDay.setInt(3, start);
                        psDay.setInt(4, Math.max(end, start));
                        psDay.setInt(5, count);
                        psDay.addBatch();

                        for (int i = start; i <= end && i < wordIds.size(); i++) {
                            psProgress.setInt(1, userId);
                            psProgress.setInt(2, planId);
                            psProgress.setInt(3, wordIds.get(i));
                            psProgress.setInt(4, day);
                            psProgress.addBatch();
                        }
                        start = end + 1;
                    }
                    psDay.executeBatch();
                    psProgress.executeBatch();
                }

                connection.commit();
                return planId;
            } catch (Exception e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (Exception e) {
            throw new RuntimeException("创建计划失败: " + e.getMessage(), e);
        }
    }

    private int countWords(int wordbookId) {
        String sql = "SELECT COUNT(*) FROM words WHERE wordbook_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordbookId);
            ResultSet rs = statement.executeQuery();
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new RuntimeException("统计词书单词失败: " + e.getMessage(), e);
        }
    }

    private List<Integer> getWordIds(Connection connection, int wordbookId) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        String sql = "SELECT id FROM words WHERE wordbook_id = ? ORDER BY id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, wordbookId);
            ResultSet rs = statement.executeQuery();
            while (rs.next()) {
                ids.add(rs.getInt("id"));
            }
        }
        return ids;
    }

    public List<String> listUserPlans(int userId) {
        String sql = """
                SELECT p.id, p.name, p.total_days, p.daily_target, w.name AS wordbook_name
                FROM plans p
                JOIN wordbooks w ON p.wordbook_id = w.id
                WHERE p.user_id = ?
                ORDER BY p.id
                """;
        List<String> list = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            ResultSet rs = statement.executeQuery();
            while (rs.next()) {
                list.add(rs.getInt("id") + " | " + rs.getString("name") + " | 词书: " + rs.getString("wordbook_name") +
                        " | " + rs.getInt("total_days") + "天 | 每天约" + rs.getInt("daily_target") + "词");
            }
        } catch (SQLException e) {
            throw new RuntimeException("查询计划失败: " + e.getMessage(), e);
        }
        return list;
    }
}
