package com.vocab;

import java.util.List;
import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        DatabaseManager db = new DatabaseManager();
        db.initialize();

        AuthService authService = new AuthService(db);
        WordbookService wordbookService = new WordbookService(db);
        PlanService planService = new PlanService(db);
        Scanner scanner = new Scanner(System.in);
        StudyService studyService = new StudyService(db, scanner);

        Integer userId = null;

        while (true) {
            if (userId == null) {
                System.out.println("\n===== 背单词系统（未登录）=====");
                System.out.println("1. 注册");
                System.out.println("2. 登录");
                System.out.println("0. 退出");
                System.out.print("请选择: ");
                String choice = scanner.nextLine().trim();

                switch (choice) {
                    case "1" -> {
                        System.out.print("用户名: ");
                        String username = scanner.nextLine().trim();
                        System.out.print("密码: ");
                        String password = scanner.nextLine().trim();
                        boolean ok = authService.register(username, password);
                        System.out.println(ok ? "注册成功" : "注册失败（用户名可能已存在）");
                    }
                    case "2" -> {
                        System.out.print("用户名: ");
                        String username = scanner.nextLine().trim();
                        System.out.print("密码: ");
                        String password = scanner.nextLine().trim();
                        userId = authService.login(username, password);
                        System.out.println(userId != null ? "登录成功" : "用户名或密码错误");
                    }
                    case "0" -> {
                        System.out.println("再见");
                        return;
                    }
                    default -> System.out.println("无效选择");
                }
                continue;
            }

            System.out.println("\n===== 背单词系统（已登录）=====");
            System.out.println("1. 创建词书");
            System.out.println("2. 导入词书CSV");
            System.out.println("3. 查看词书");
            System.out.println("4. 创建计划（按N天拆分）");
            System.out.println("5. 创建计划（按每日数量拆分）");
            System.out.println("6. 查看我的计划");
            System.out.println("7. 当天背诵");
            System.out.println("8. 当天复习");
            System.out.println("9. 查看计划进度");
            System.out.println("10. 退出登录");
            System.out.print("请选择: ");
            String choice = scanner.nextLine().trim();

            try {
                switch (choice) {
                    case "1" -> {
                        System.out.print("词书名称: ");
                        String name = scanner.nextLine().trim();
                        System.out.print("词书描述: ");
                        String desc = scanner.nextLine().trim();
                        int id = wordbookService.createWordbook(name, desc);
                        System.out.println("创建成功，词书ID=" + id);
                    }
                    case "2" -> {
                        System.out.print("词书ID: ");
                        int wordbookId = Integer.parseInt(scanner.nextLine().trim());
                        System.out.print("CSV路径（例如 words.csv）: ");
                        String path = scanner.nextLine().trim();
                        wordbookService.importFromCsv(wordbookId, path);
                        System.out.println("导入完成，当前词数: " + wordbookService.countWords(wordbookId));
                    }
                    case "3" -> {
                        List<String> list = wordbookService.listWordbooks();
                        if (list.isEmpty()) {
                            System.out.println("暂无词书");
                        } else {
                            list.forEach(System.out::println);
                        }
                    }
                    case "4" -> {
                        System.out.print("词书ID: ");
                        int wordbookId = Integer.parseInt(scanner.nextLine().trim());
                        System.out.print("计划名: ");
                        String name = scanner.nextLine().trim();
                        System.out.print("总天数N: ");
                        int days = Integer.parseInt(scanner.nextLine().trim());
                        int planId = planService.createPlanByDays(userId, wordbookId, name, days);
                        System.out.println("计划创建成功，计划ID=" + planId);
                    }
                    case "5" -> {
                        System.out.print("词书ID: ");
                        int wordbookId = Integer.parseInt(scanner.nextLine().trim());
                        System.out.print("计划名: ");
                        String name = scanner.nextLine().trim();
                        System.out.print("每日单词数量: ");
                        int daily = Integer.parseInt(scanner.nextLine().trim());
                        int planId = planService.createPlanByDailyTarget(userId, wordbookId, name, daily);
                        System.out.println("计划创建成功，计划ID=" + planId);
                    }
                    case "6" -> {
                        List<String> plans = planService.listUserPlans(userId);
                        if (plans.isEmpty()) {
                            System.out.println("暂无计划");
                        } else {
                            plans.forEach(System.out::println);
                        }
                    }
                    case "7" -> {
                        System.out.print("计划ID: ");
                        int planId = Integer.parseInt(scanner.nextLine().trim());
                        System.out.print("第几天: ");
                        int day = Integer.parseInt(scanner.nextLine().trim());
                        studyService.memorizeDay(userId, planId, day);
                    }
                    case "8" -> {
                        System.out.print("计划ID: ");
                        int planId = Integer.parseInt(scanner.nextLine().trim());
                        System.out.print("第几天: ");
                        int day = Integer.parseInt(scanner.nextLine().trim());
                        studyService.reviewDay(userId, planId, day);
                    }
                    case "9" -> {
                        System.out.print("计划ID: ");
                        int planId = Integer.parseInt(scanner.nextLine().trim());
                        studyService.printPlanProgress(userId, planId);
                    }
                    case "10" -> {
                        userId = null;
                        System.out.println("已退出登录");
                    }
                    default -> System.out.println("无效选择");
                }
            } catch (Exception e) {
                System.out.println("操作失败: " + e.getMessage());
            }
        }
    }
}
