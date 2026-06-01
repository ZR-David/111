package com.vocab;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class UiMain {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            VocabFrame frame = new VocabFrame();
            frame.setVisible(true);
        });
    }
}

class VocabFrame extends JFrame {
    private static final Color BG = new Color(246, 247, 250);
    private static final Color PRIMARY = new Color(53, 110, 227);
    private static final Color TEXT = new Color(25, 30, 42);
    private static final Color SUB_TEXT = new Color(105, 112, 128);
    private static final String CSV_PATH_WORD = "D:\\Desktop\\项目\\背单词\\word.csv";
    private static final String CSV_PATH_WORDS = "D:\\Desktop\\项目\\背单词\\words.csv";
    private static final String CSV_ENV_KEY = "VOCAB_CSV_PATH";

    private final Random random = new Random();
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CardLayout pageLayout = new CardLayout();
    private final JPanel pages = new JPanel(pageLayout);

    // Local in-memory "words table".
    private final List<WordItem> wordsTable = new ArrayList<>();
    private final Map<String, List<WordItem>> wordbookMap = new LinkedHashMap<>();
    private final LinkedList<WordItem> reviewQueue = new LinkedList<>();
    private final Set<String> reviewSet = new HashSet<>();
    private Path selectedCsvPath;

    private String selectedWordbook = "参考词库";
    private int dailyTarget = 50;
    private int todayPlan = 0;
    private int studiedToday = 0;

    private List<WordItem> todayStudyList = new ArrayList<>();
    private int studyIndex = 0;
    private WordItem currentStudyWord;
    private boolean meaningShown = false;
    private boolean waitingOutsideForNext = false;

    private WordItem currentReviewWord;
    private int reviewedCount = 0;
    private boolean reviewAnswered = false;

    private JLabel timeLabel;
    private JLabel statusLabel;
    private JLabel selectedBookLabel;
    private JLabel targetLabel;
    private JLabel requiredDaysLabel;

    private JLabel studyProgressLabel;
    private JLabel studyWordLabel;
    private JLabel studyMetaLabel;
    private JTextArea studyDetailArea;

    private JLabel reviewProgressLabel;
    private JLabel reviewWordLabel;
    private JLabel reviewMetaLabel;
    private List<JButton> reviewOptions;
    private JPanel reviewFeedbackPanel;
    private JLabel reviewFeedbackLabel;
    private JTextArea reviewExampleArea;

    VocabFrame() {
        setTitle("背单词");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(430, 860);
        setMinimumSize(new Dimension(400, 760));
        setLocationRelativeTo(null);

        wordbookMap.put("参考词库", new ArrayList<>());

        pages.add(buildHomePage(), "home");
        pages.add(buildStudyPage(), "study");
        pages.add(buildReviewPage(), "review");
        setContentPane(pages);

        startClock();
        refreshHomeStatus();
        pageLayout.show(pages, "home");
    }

    private JPanel buildHomePage() {
        JPanel root = createRoot();

        timeLabel = new JLabel("北京时间: -", SwingConstants.CENTER);
        timeLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 15));
        timeLabel.setForeground(SUB_TEXT);

        JLabel title = new JLabel("背单词", SwingConstants.CENTER);
        title.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 44));
        title.setForeground(TEXT);

        statusLabel = new JLabel("今日已背 0/0 | 待复习 0 个", SwingConstants.CENTER);
        statusLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 23));
        statusLabel.setForeground(SUB_TEXT);

        JButton startBtn = primaryButton("开始背单词", 26);
        startBtn.setForeground(PRIMARY);
        startBtn.setBackground(Color.WHITE);
        startBtn.setBorder(BorderFactory.createLineBorder(PRIMARY, 2));
        startBtn.addActionListener(e -> {
            startStudySession();
            if (!todayStudyList.isEmpty()) {
                pageLayout.show(pages, "study");
            }
        });

        JButton reviewBtn = outlineButton("复习今日单词", 23);
        reviewBtn.addActionListener(e -> enterReviewPage());

        selectedBookLabel = new JLabel("词库: " + selectedWordbook, SwingConstants.CENTER);
        selectedBookLabel.setForeground(SUB_TEXT);
        selectedBookLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 16));

        targetLabel = new JLabel("每日目标: " + dailyTarget + " 个", SwingConstants.CENTER);
        targetLabel.setForeground(SUB_TEXT);
        targetLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 16));

        requiredDaysLabel = new JLabel("需背天数: 0 天", SwingConstants.CENTER);
        requiredDaysLabel.setForeground(SUB_TEXT);
        requiredDaysLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 16));

        JButton chooseBookBtn = smallButton("词库选择");
        chooseBookBtn.addActionListener(e -> chooseWordbookAndImport());

        JButton targetBtn = smallButton("每日目标设置");
        targetBtn.addActionListener(e -> setDailyTarget());

        JPanel center = new JPanel();
        center.setOpaque(false);
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.add(timeLabel);
        center.add(Box.createVerticalStrut(14));
        center.add(title);
        center.add(Box.createVerticalStrut(20));
        center.add(statusLabel);
        center.add(Box.createVerticalStrut(86));
        center.add(wrap(startBtn));
        center.add(Box.createVerticalStrut(18));
        center.add(wrap(reviewBtn));
        center.add(Box.createVerticalStrut(40));
        center.add(selectedBookLabel);
        center.add(Box.createVerticalStrut(8));
        center.add(targetLabel);
        center.add(Box.createVerticalStrut(8));
        center.add(requiredDaysLabel);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 10));
        bottom.setOpaque(false);
        bottom.add(chooseBookBtn);
        bottom.add(targetBtn);

        root.add(center, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildStudyPage() {
        JPanel root = createRoot();

        JButton backBtn = textButton("< 返回");
        backBtn.addActionListener(e -> {
            refreshHomeStatus();
            pageLayout.show(pages, "home");
        });

        studyProgressLabel = new JLabel("0/0", SwingConstants.RIGHT);
        studyProgressLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 16));
        studyProgressLabel.setForeground(SUB_TEXT);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(backBtn, BorderLayout.WEST);
        top.add(studyProgressLabel, BorderLayout.EAST);

        studyWordLabel = new JLabel("-", SwingConstants.LEFT);
        studyWordLabel.setFont(new Font("Segoe UI", Font.BOLD, 62));
        studyWordLabel.setForeground(TEXT);
        studyWordLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        studyMetaLabel = new JLabel("/-/ -", SwingConstants.LEFT);
        studyMetaLabel.setFont(new Font("Segoe UI", Font.PLAIN, 28));
        studyMetaLabel.setForeground(SUB_TEXT);
        studyMetaLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel tipLabel = new JLabel("单击按钮以外区域可查看释义", SwingConstants.LEFT);
        tipLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 16));
        tipLabel.setForeground(new Color(165, 170, 181));
        tipLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        studyDetailArea = new JTextArea();
        studyDetailArea.setEditable(false);
        studyDetailArea.setLineWrap(true);
        studyDetailArea.setWrapStyleWord(true);
        studyDetailArea.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 19));
        studyDetailArea.setOpaque(false);
        studyDetailArea.setText(" ");
        studyDetailArea.setPreferredSize(new Dimension(340, 180));
        studyDetailArea.setMaximumSize(new Dimension(Integer.MAX_VALUE, 180));
        studyDetailArea.setMinimumSize(new Dimension(300, 180));
        studyDetailArea.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel center = new JPanel();
        center.setOpaque(false);
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.setBorder(new EmptyBorder(70, 26, 10, 26));
        center.add(studyWordLabel);
        center.add(Box.createVerticalStrut(18));
        center.add(studyMetaLabel);
        center.add(Box.createVerticalStrut(34));
        center.add(tipLabel);
        center.add(Box.createVerticalStrut(14));
        center.add(studyDetailArea);
        center.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                handleStudyOutsideClick();
            }
        });

        JButton unknownBtn = primaryButton("不认识", 19);
        unknownBtn.setForeground(PRIMARY);
        unknownBtn.setBackground(Color.WHITE);
        unknownBtn.setBorder(BorderFactory.createLineBorder(PRIMARY, 2));
        unknownBtn.addActionListener(e -> handleUnknown());

        JButton knownBtn = outlineButton("认识", 19);
        knownBtn.addActionListener(e -> handleKnown());

        JButton keyBtn = outlineButton("标记重点", 19);
        keyBtn.addActionListener(e -> handleKey());

        JPanel bottom = new JPanel(new GridLayout(2, 1, 0, 10));
        bottom.setOpaque(false);
        bottom.setBorder(new EmptyBorder(10, 26, 24, 26));
        bottom.add(unknownBtn);

        JPanel bottom2 = new JPanel(new GridLayout(1, 2, 12, 0));
        bottom2.setOpaque(false);
        bottom2.add(knownBtn);
        bottom2.add(keyBtn);
        bottom.add(bottom2);

        root.add(top, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildReviewPage() {
        JPanel root = createRoot();

        JButton backBtn = textButton("< 返回");
        backBtn.addActionListener(e -> {
            refreshHomeStatus();
            pageLayout.show(pages, "home");
        });

        reviewProgressLabel = new JLabel("已复习 0/0", SwingConstants.RIGHT);
        reviewProgressLabel.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 16));
        reviewProgressLabel.setForeground(SUB_TEXT);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(backBtn, BorderLayout.WEST);
        top.add(reviewProgressLabel, BorderLayout.EAST);

        reviewWordLabel = new JLabel("-", SwingConstants.LEFT);
        reviewWordLabel.setFont(new Font("Segoe UI", Font.BOLD, 58));
        reviewWordLabel.setForeground(TEXT);
        reviewWordLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        reviewWordLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));

        reviewMetaLabel = new JLabel("/-/ -", SwingConstants.LEFT);
        reviewMetaLabel.setFont(new Font("Segoe UI", Font.PLAIN, 26));
        reviewMetaLabel.setForeground(SUB_TEXT);
        reviewMetaLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        reviewMetaLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));

        JPanel optionPanel = new JPanel(new GridLayout(4, 1, 0, 12));
        optionPanel.setOpaque(false);
        optionPanel.setBorder(new EmptyBorder(10, 26, 0, 26));
        reviewOptions = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            JButton btn = optionButton("-");
            btn.addActionListener(e -> reviewChoose(((JButton) e.getSource()).getText()));
            reviewOptions.add(btn);
            optionPanel.add(btn);
        }

        reviewFeedbackLabel = new JLabel(" ", SwingConstants.LEFT);
        reviewFeedbackLabel.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 22));

        reviewExampleArea = new JTextArea();
        reviewExampleArea.setEditable(false);
        reviewExampleArea.setLineWrap(true);
        reviewExampleArea.setWrapStyleWord(true);
        reviewExampleArea.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 18));
        reviewExampleArea.setOpaque(false);

        reviewFeedbackPanel = new JPanel(new BorderLayout(0, 8));
        reviewFeedbackPanel.setBorder(new EmptyBorder(10, 14, 10, 14));
        reviewFeedbackPanel.add(reviewFeedbackLabel, BorderLayout.NORTH);
        reviewFeedbackPanel.add(reviewExampleArea, BorderLayout.CENTER);
        reviewFeedbackPanel.setVisible(false);

        JPanel feedbackWrap = new JPanel(new BorderLayout());
        feedbackWrap.setOpaque(false);
        feedbackWrap.setBorder(new EmptyBorder(10, 26, 10, 26));
        feedbackWrap.add(reviewFeedbackPanel, BorderLayout.CENTER);

        JPanel center = new JPanel();
        center.setOpaque(false);
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.add(reviewWordLabel);
        center.add(Box.createVerticalStrut(10));
        center.add(reviewMetaLabel);
        center.add(Box.createVerticalStrut(8));
        center.add(optionPanel);
        center.add(feedbackWrap);

        MouseAdapter nextOnOutside = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (reviewAnswered) {
                    loadNextReviewWord();
                }
            }
        };
        root.addMouseListener(nextOnOutside);
        center.addMouseListener(nextOnOutside);
        reviewWordLabel.addMouseListener(nextOnOutside);
        reviewMetaLabel.addMouseListener(nextOnOutside);
        feedbackWrap.addMouseListener(nextOnOutside);

        root.add(top, BorderLayout.NORTH);
        root.add(center, BorderLayout.CENTER);
        return root;
    }

    private void startClock() {
        Timer timer = new Timer(1000, e -> {
            ZonedDateTime now = ZonedDateTime.now(ZoneId.of("Asia/Shanghai"));
            timeLabel.setText("北京时间: " + dtf.format(now));
        });
        timer.setInitialDelay(0);
        timer.start();
    }

    private void chooseWordbookAndImport() {
        Path chosen = chooseCsvFile();
        if (chosen != null) {
            selectedCsvPath = chosen;
        }

        List<WordItem> imported = importCsv("参考词库");
        if (imported.isEmpty()) {
            JOptionPane.showMessageDialog(this, "导入失败或CSV为空");
            return;
        }

        selectedWordbook = "参考词库";
        selectedBookLabel.setText("词库: " + selectedWordbook);
        studiedToday = 0;
        reviewQueue.clear();
        reviewSet.clear();
        todayPlan = Math.min(dailyTarget, imported.size());
        int days = (int) Math.ceil(imported.size() / 50.0);
        requiredDaysLabel.setText("需背天数: " + days + " 天");
        refreshHomeStatus();
        JOptionPane.showMessageDialog(this, "导入成功，词数: " + imported.size());
    }

    private Path chooseCsvFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择词库CSV文件");
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setFileFilter(new FileNameExtensionFilter("CSV 文件 (*.csv)", "csv"));
        if (selectedCsvPath != null && Files.exists(selectedCsvPath)) {
            chooser.setSelectedFile(selectedCsvPath.toFile());
        }

        int result = chooser.showOpenDialog(this);
        if (result == JFileChooser.APPROVE_OPTION && chooser.getSelectedFile() != null) {
            return chooser.getSelectedFile().toPath();
        }
        return null;
    }

    private List<WordItem> importCsv(String book) {
        Path path = resolveCsvPath();
        if (path == null) {
            JOptionPane.showMessageDialog(this,
                    "找不到CSV。可设置环境变量 " + CSV_ENV_KEY + "，或将文件放在运行目录下的 word.csv / words.csv");
            return List.of();
        }

        List<WordItem> all = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                if (first) {
                    first = false;
                    continue;
                }
                String[] c = parseCsvLine(line);
                if (c.length < 4) {
                    continue;
                }
                String word = c[0].trim();
                String pos = c[1].trim();
                String meaning = c[2].trim();
                String example = c.length >= 5 ? c[4].trim() : c[3].trim();
                all.add(new WordItem(word, pos, meaning, example, book));
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "读取CSV失败: " + e.getMessage());
            return List.of();
        }

        List<WordItem> bucket = new ArrayList<>();
        for (WordItem w : all) {
            bucket.add(new WordItem(w.word(), w.pos(), w.meaning(), w.example(), book));
        }
        wordbookMap.put(book, new ArrayList<>(bucket));

        wordsTable.removeIf(w -> w.book().equals(book));
        wordsTable.addAll(bucket);
        return bucket;
    }

    private Path resolveCsvPath() {
        List<Path> candidates = new ArrayList<>();

        // 0) Use the file selected in UI first.
        if (selectedCsvPath != null) {
            candidates.add(selectedCsvPath);
        }

        // 1) Allow explicit override through environment variable.
        String envPath = System.getenv(CSV_ENV_KEY);
        if (envPath != null && !envPath.isBlank()) {
            candidates.add(Path.of(envPath.trim()));
        }

        // 2) Prefer relative paths in the current working directory.
        candidates.add(Path.of("word.csv"));
        candidates.add(Path.of("words.csv"));

        // 3) Backward-compatible fallback to previous absolute paths.
        candidates.add(Path.of(CSV_PATH_WORD));
        candidates.add(Path.of(CSV_PATH_WORDS));

        for (Path candidate : candidates) {
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private void setDailyTarget() {
        int total = selectedWords().size();
        if (total == 0) {
            JOptionPane.showMessageDialog(this, "请先选择词库并导入CSV");
            return;
        }

        String input = JOptionPane.showInputDialog(this, "输入1到100的整数", dailyTarget);
        if (input == null) {
            return;
        }

        try {
            int v = Integer.parseInt(input.trim());
            if (v < 1 || v > 100) {
                JOptionPane.showMessageDialog(this, "请输入1到100之间的整数");
                return;
            }
            dailyTarget = v;
            todayPlan = Math.min(dailyTarget, total);
            targetLabel.setText("每日目标: " + dailyTarget + " 个");
            refreshHomeStatus();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "请输入有效整数");
        }
    }

    private void startStudySession() {
        List<WordItem> words = new ArrayList<>(selectedWords());
        if (words.isEmpty()) {
            JOptionPane.showMessageDialog(this, "请先选择词库并导入CSV");
            return;
        }

        if (todayPlan <= 0) {
            todayPlan = Math.min(dailyTarget, words.size());
        }

        Collections.shuffle(words, random);
        int plan = Math.min(todayPlan, words.size());
        todayStudyList = new ArrayList<>(words.subList(0, plan));
        studyIndex = 0;
        studiedToday = 0;
        loadNextStudyWord();
        refreshHomeStatus();
    }

    private void loadNextStudyWord() {
        if (studyIndex >= todayStudyList.size()) {
            JOptionPane.showMessageDialog(this, "今日背诵完成");
            refreshHomeStatus();
            pageLayout.show(pages, "home");
            return;
        }

        currentStudyWord = todayStudyList.get(studyIndex);
        studyProgressLabel.setText((studyIndex + 1) + "/" + todayPlan);
        studyWordLabel.setText(currentStudyWord.word());
        studyMetaLabel.setText("/-/ " + safe(currentStudyWord.pos()));
        studyDetailArea.setText(" ");
        meaningShown = false;
        waitingOutsideForNext = false;
    }

    private void handleUnknown() {
        if (currentStudyWord == null) {
            return;
        }
        addReview(currentStudyWord);
        showMeaning();
        JOptionPane.showMessageDialog(this, "释义: " + safe(currentStudyWord.meaning()));
        waitingOutsideForNext = true;
    }

    private void handleKnown() {
        if (currentStudyWord == null) {
            return;
        }
        studiedToday++;
        studyIndex++;
        refreshHomeStatus();
        loadNextStudyWord();
    }

    private void handleKey() {
        if (currentStudyWord == null) {
            return;
        }
        addReview(currentStudyWord);
        studiedToday++;
        studyIndex++;
        refreshHomeStatus();
        loadNextStudyWord();
    }

    private void handleStudyOutsideClick() {
        if (currentStudyWord == null) {
            return;
        }
        if (!meaningShown) {
            showMeaning();
            return;
        }
        if (waitingOutsideForNext) {
            studiedToday++;
            studyIndex++;
            refreshHomeStatus();
            loadNextStudyWord();
        }
    }

    private void showMeaning() {
        meaningShown = true;
        studyDetailArea.setText("释义: " + safe(currentStudyWord.meaning()) + "\n\n例句: " + safe(currentStudyWord.example()));
        revalidate();
        repaint();
    }

    private void enterReviewPage() {
        if (studiedToday == 0) {
            JOptionPane.showMessageDialog(this, "您今日还未背单词");
            startStudySession();
            if (!todayStudyList.isEmpty()) {
                pageLayout.show(pages, "study");
            }
            return;
        }

        if (todayPlan > 0 && studiedToday >= todayPlan) {
            JOptionPane.showMessageDialog(this, "明天再来吧");
            pageLayout.show(pages, "home");
            return;
        }

        if (reviewQueue.isEmpty()) {
            JOptionPane.showMessageDialog(this, "复习列表为空");
            pageLayout.show(pages, "home");
            return;
        }

        reviewedCount = 0;
        loadNextReviewWord();
        pageLayout.show(pages, "review");
    }

    private void loadNextReviewWord() {
        if (reviewQueue.isEmpty()) {
            JOptionPane.showMessageDialog(this, "复习结束");
            refreshHomeStatus();
            pageLayout.show(pages, "home");
            return;
        }

        currentReviewWord = reviewQueue.pollFirst();
        reviewSet.remove(key(currentReviewWord));
        reviewedCount++;

        reviewProgressLabel.setText("已复习 " + reviewedCount + "/" + (reviewedCount + reviewQueue.size()));
        reviewWordLabel.setText(currentReviewWord.word());
        reviewMetaLabel.setText("/-/ " + safe(currentReviewWord.pos()));

        reviewAnswered = false;
        reviewFeedbackPanel.setVisible(false);
        reviewFeedbackLabel.setText(" ");
        reviewExampleArea.setText("");
        resetOptionStyles();

        List<String> options = reviewOptionsFor(currentReviewWord);
        for (int i = 0; i < reviewOptions.size(); i++) {
            reviewOptions.get(i).setText(options.get(i));
        }
    }

    private void reviewChoose(String selectedMeaning) {
        if (currentReviewWord == null) {
            return;
        }
        if (reviewAnswered) {
            return;
        }

        boolean correct = safe(currentReviewWord.meaning()).equals(selectedMeaning);
        JButton rightBtn = null;
        JButton clickedBtn = null;
        for (JButton b : reviewOptions) {
            if (b.getText().equals(safe(currentReviewWord.meaning()))) {
                rightBtn = b;
            }
            if (b.getText().equals(selectedMeaning)) {
                clickedBtn = b;
            }
        }

        if (rightBtn != null) {
            rightBtn.setBackground(new Color(222, 242, 225));
            rightBtn.setBorder(BorderFactory.createLineBorder(new Color(84, 181, 90), 2));
        }

        if (correct) {
            reviewFeedbackPanel.setBackground(new Color(226, 245, 230));
            reviewFeedbackLabel.setForeground(new Color(84, 181, 90));
            reviewFeedbackLabel.setText("√ 答对啦！");
            reviewExampleArea.setText("例句: " + safe(currentReviewWord.example()));
        } else {
            if (clickedBtn != null) {
                clickedBtn.setBackground(new Color(252, 230, 230));
                clickedBtn.setBorder(BorderFactory.createLineBorder(new Color(218, 71, 71), 2));
            }
            reviewFeedbackPanel.setBackground(new Color(253, 236, 236));
            reviewFeedbackLabel.setForeground(new Color(218, 71, 71));
            reviewFeedbackLabel.setText("x 正确答案: " + safe(currentReviewWord.meaning()));
            reviewExampleArea.setText("例句: " + safe(currentReviewWord.example()));
            addReview(currentReviewWord);
        }

        reviewFeedbackPanel.setVisible(true);
        reviewAnswered = true;
        refreshHomeStatus();
    }

    private List<String> reviewOptionsFor(WordItem w) {
        List<String> allMeanings = new ArrayList<>();
        for (WordItem item : wordsTable) {
            if (!item.word().equalsIgnoreCase(w.word()) && !item.meaning().isBlank()) {
                allMeanings.add(item.meaning());
            }
        }
        Collections.shuffle(allMeanings, random);

        List<String> options = new ArrayList<>();
        options.add(w.meaning());
        for (String m : allMeanings) {
            if (!options.contains(m)) {
                options.add(m);
            }
            if (options.size() >= 4) {
                break;
            }
        }
        while (options.size() < 4) {
            options.add("(空)");
        }
        Collections.shuffle(options, random);
        return options;
    }

    private void addReview(WordItem w) {
        String k = key(w);
        if (!reviewSet.contains(k)) {
            reviewQueue.addLast(w);
            reviewSet.add(k);
        }
    }

    private void refreshHomeStatus() {
        if (todayPlan <= 0) {
            todayPlan = Math.min(dailyTarget, selectedWords().size());
        }
        statusLabel.setText("今日已背 " + studiedToday + "/" + todayPlan + " | 待复习 " + reviewQueue.size() + " 个");
    }

    private List<WordItem> selectedWords() {
        return wordbookMap.getOrDefault(selectedWordbook, List.of());
    }

    private void resetOptionStyles() {
        for (JButton b : reviewOptions) {
            b.setBackground(new Color(249, 250, 252));
            b.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(224, 227, 235)),
                    BorderFactory.createEmptyBorder(8, 12, 8, 12)
            ));
        }
    }

    private String[] parseCsvLine(String line) {
        List<String> parts = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    token.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
                continue;
            }

            if (ch == ',' && !inQuotes) {
                parts.add(token.toString().trim());
                token.setLength(0);
                continue;
            }

            token.append(ch);
        }

        parts.add(token.toString().trim());
        return parts.toArray(new String[0]);
    }

    private String key(WordItem w) {
        return w.book() + "|" + w.word().toLowerCase();
    }

    private String safe(String s) {
        return (s == null || s.isBlank()) ? "-" : s;
    }

    private JPanel createRoot() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BG);
        p.setBorder(new EmptyBorder(18, 14, 10, 14));
        return p;
    }

    private JButton primaryButton(String text, int size) {
        JButton b = new JButton(text);
        b.setFont(new Font("Microsoft YaHei UI", Font.BOLD, size));
        b.setBackground(PRIMARY);
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        return b;
    }

    private JButton outlineButton(String text, int size) {
        JButton b = new JButton(text);
        b.setFont(new Font("Microsoft YaHei UI", Font.BOLD, size));
        b.setBackground(new Color(246, 248, 251));
        b.setForeground(PRIMARY);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createLineBorder(PRIMARY, 2));
        return b;
    }

    private JButton optionButton(String text) {
        JButton b = new JButton(text);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 20));
        b.setBackground(new Color(249, 250, 252));
        b.setForeground(TEXT);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(224, 227, 235)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)
        ));
        return b;
    }

    private JButton smallButton(String text) {
        JButton b = new JButton(text);
        b.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 14));
        b.setFocusPainted(false);
        b.setBackground(new Color(236, 239, 245));
        b.setForeground(new Color(98, 106, 126));
        b.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        return b;
    }

    private JButton textButton(String text) {
        JButton b = new JButton(text);
        b.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, 15));
        b.setFocusPainted(false);
        b.setContentAreaFilled(false);
        b.setBorder(BorderFactory.createEmptyBorder(6, 4, 6, 4));
        b.setForeground(new Color(70, 77, 95));
        return b;
    }

    private JPanel wrap(JComponent c) {
        JPanel p = new JPanel(new BorderLayout());
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(0, 22, 0, 22));
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    private record WordItem(String word, String pos, String meaning, String example, String book) {
    }
}
