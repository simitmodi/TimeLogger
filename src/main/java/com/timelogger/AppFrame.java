package com.timelogger;

import com.timelogger.studyday.SessionAllocation;
import com.timelogger.studyday.StudyDayMode;
import com.timelogger.studyday.StudyDayPreferences;
import com.timelogger.studyday.StudyDayRange;
import com.timelogger.studyday.StudyDayService;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SpinnerNumberModel;
import javax.swing.SpinnerDateModel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.KeyStroke;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.Image;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.BasicStroke;
import java.awt.RenderingHints;
import java.awt.GradientPaint;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.event.MouseEvent;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class AppFrame extends JFrame {
    private final StorageService storageService = new StorageService();
    private final ExportService exportService = new ExportService();
    private final ReminderService reminderService = new ReminderService(storageService);
    private final StudyDayService studyDayService = new StudyDayService(storageService.loadStudyDayPreferences());
    private RemindersPanel remindersPanel;

    // --- System Tray and Notifications ---
    private TrayIcon trayIcon = null;
    private boolean trayIconAdded = false;
    private int currentSessionPauseCount = 0;
    private boolean stopwatchBreakNotificationSent = false;
    private boolean timerBreakNotificationSent = false;
    private boolean goalNotificationSentToday = false;
    private LocalDate lastGoalCheckDate = studyDayService.getCurrentStudyDate();

    // --- Insights Tab UI Elements ---
    private final JLabel burnoutRiskLabel = new JLabel("0%", SwingConstants.CENTER);
    private final JLabel burnoutStatusLabel = new JLabel("Calculating...", SwingConstants.CENTER);
    private final JLabel productivityIndexLabel = new JLabel("0/100", SwingConstants.CENTER);
    private final javax.swing.JProgressBar productivityProgress = new javax.swing.JProgressBar(0, 100);
    private final JPanel warningsContainer = new JPanel();
    private final JLabel insightDetailHours = new JLabel("-");
    private final JLabel insightDetailDays = new JLabel("-");
    private final JLabel insightDetailLateNights = new JLabel("-");
    private final JLabel insightDetailBreakRatio = new JLabel("-");
    private final JLabel insightDetailMidSessionBreaks = new JLabel("-");
    private final JLabel insightDetailEfficiency = new JLabel("-");
    private final JLabel insightDetailAttentionSpan = new JLabel("-");
    private final JLabel insightDetailFocusScore = new JLabel("-");
    private final JLabel insightDetailTotalXp = new JLabel("-");
    private final JLabel insightDetailAvgXp = new JLabel("-");
    private javax.swing.JCheckBox enableNotificationsCheckbox;
    private javax.swing.JCheckBox enableBreakRemindersCheckbox;

    final List<String> subjects;
    private final DefaultListModel<String> subjectsListModel = new DefaultListModel<>();

    private final DefaultTableModel sessionsTableModel = new DefaultTableModel(
        new Object[]{"Date", "Type", "Subject", "Activity", "Start", "End", "Duration"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    private final JLabel stopwatchTimeLabel = new JLabel("00:00:00", SwingConstants.CENTER);
    private final JLabel stopwatchSubjectLabel = new JLabel("Subject: -", SwingConstants.CENTER);
    private final JLabel stopwatchDetailLabel = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel stopwatchStatsLabel = new JLabel("Today: 0m • Pauses: 0", SwingConstants.CENTER);
    private final JLabel stopwatchTargetCountdownLabel = new JLabel("0d 0h 0m 0s left for 06 Feb 2026", SwingConstants.CENTER);
    private final ChronographDialPanel chronographDialPanel = new ChronographDialPanel();
    private final JPanel stopwatchCenterCard = new JPanel(new java.awt.CardLayout());
    private final ModernButton stopwatchStyleToggleButton = new ModernButton("Analog", ModernButton.ButtonStyle.STANDARD);
    private String stopwatchStyle = "DIGITAL";
    final JComboBox<String> stopwatchSubjectCombo = new JComboBox<>();
    final JComboBox<String> stopwatchActivityTypeCombo = new JComboBox<>(new String[]{"General", "Questions", "Lecture", "Revision", "Test"});
    final JPanel stopwatchActivitySubPanel = new JPanel(new java.awt.CardLayout()) {
        @Override
        public Dimension getPreferredSize() {
            for (java.awt.Component child : getComponents()) {
                if (child.isVisible()) {
                    return child.getPreferredSize();
                }
            }
            return super.getPreferredSize();
        }
    };
    final JTextField stopwatchActivityField = new JTextField(20);
    final JComboBox<String> stopwatchQuestionTypeCombo = new JComboBox<>(new String[]{
        "DPP Questions", "Practice Book Questions", "Previous Year Questions"
    });
    final JComboBox<String> stopwatchQuestionDescCombo = new JComboBox<>();
    private ModernButton stopwatchCalcBtn;
    private final JPanel stopwatchCalcRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 4));
    private final JPanel stopwatchBottomRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 0));
    private ModernCardPanel stopwatchCard;
    final JTextField stopwatchChapterField = new JTextField(5);
    final JTextField stopwatchLectureField = new JTextField(5);
    final JComboBox<String> stopwatchRevisionTopicCombo = new JComboBox<>();
    final JComboBox<String> stopwatchTestTypeCombo = new JComboBox<>(new String[]{
        "Weekly Test", "Topic-wise Test", "Subject-wise Test", "Multi-Subject Test", "Full-Length Mock"
    });
    final JTextField stopwatchTestNameField = new JTextField(15);
    private JLabel stopwatchTestNameLabel;
    private final JLabel stopwatchSubjectCaptionLabel = new JLabel("Subject:");
    private final JButton stopwatchMultiSubjectBtn = new JButton("Select Subjects...");
    private final java.util.Set<String> selectedMultiSubjects = new java.util.LinkedHashSet<>();
    private final ModernButton stopwatchStartButton = new ModernButton("Start", ModernButton.ButtonStyle.PRIMARY);
    private final ModernButton stopwatchPauseResumeButton = new ModernButton("Pause", ModernButton.ButtonStyle.WARNING);
    private final ModernButton stopwatchStopButton = new ModernButton("Stop & Log", ModernButton.ButtonStyle.SUCCESS);
    private final ModernButton stopwatchResetButton = new ModernButton("Reset", ModernButton.ButtonStyle.OUTLINE);

    private boolean stopwatchRunning = false;
    private boolean stopwatchStarted = false;
    private long stopwatchElapsedMillis = 0;
    private long stopwatchStartNano = 0;
    private LocalDateTime stopwatchSessionStart;
    private String stopwatchSubject;
    private final Timer stopwatchUiTimer;

    private final JLabel timerTimeLabel = new JLabel("00:00:00", SwingConstants.CENTER);
    private final JLabel timerSubjectLabel = new JLabel("Subject: -", SwingConstants.CENTER);
    private final JLabel timerStatsLabel = new JLabel("Today: 0m • Pauses: 0", SwingConstants.CENTER);
    private final JSpinner hoursSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 99, 1));
    private final JSpinner minutesSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 59, 1));
    private final JSpinner secondsSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 59, 1));
    final JComboBox<String> timerSubjectCombo = new JComboBox<>();
    private final ModernButton timerStartButton = new ModernButton("Start", ModernButton.ButtonStyle.PRIMARY);
    private final ModernButton timerPauseResumeButton = new ModernButton("Pause", ModernButton.ButtonStyle.WARNING);
    private final ModernButton timerStopButton = new ModernButton("Stop", ModernButton.ButtonStyle.SUCCESS);
    private final ModernButton timerResetButton = new ModernButton("Reset", ModernButton.ButtonStyle.OUTLINE);

    private boolean timerRunning = false;
    private boolean timerStarted = false;
    private long timerTotalSeconds = 0;
    private long timerRemainingSeconds = 0;
    private LocalDateTime timerSessionStart;
    private final Timer timerTick;

    // MiniWindow reference removed (mini mode discarded)
    private JTabbedPane tabs;
    private SessionRecord resumedSession = null;
    private String previousAnalysisPeriod = "All Time";
    private LocalDate customAnalysisStartDate = null;
    private LocalDate customAnalysisEndDate = null;

    private final JComboBox<String> logsSubjectFilterCombo = new JComboBox<>();
    private final JComboBox<String> logsModeFilterCombo = new JComboBox<>(new String[]{"All Modes", "Stopwatch", "Timer"});
    private final JComboBox<String> logsDateFilterCombo = new JComboBox<>(new String[]{"All Dates", "Today", "Yesterday", "This Week", "This Month", "Custom Range..."});
    private String previousLogsDatePeriod = "All Dates";
    private LocalDate customLogsStartDate = null;
    private LocalDate customLogsEndDate = null;
    private final JTextField logsSearchField = new JTextField(15);
    private final List<SessionRecord> displayedSessions = new java.util.ArrayList<>();
    private JTable logsTable;
    private final java.util.Map<Integer, java.util.Set<String>> columnFilters = new java.util.HashMap<>();

    final ModernButton exportWeeklyButton = new ModernButton("Export Weekly XLSX");
    final ModernButton exportMonthlyButton = new ModernButton("Export Monthly XLSX");
    private final JLabel exportInfoLabel = new JLabel();

    final JLabel totalSessionsValueLabel = new JLabel("-");
    private JComboBox<String> sessionsFilterCombo;
    final JLabel totalDurationValueLabel = new JLabel("-");
    final JLabel xpValueLabel = new JLabel("-");
    final JLabel xpBreakdownLabel = new JLabel("-");
    final JLabel xpAnalyticsLabel = new JLabel("-");
    final JLabel xpRateLabel = new JLabel("-");
    final DefaultTableModel dailyXpAnalysisModel = new DefaultTableModel(
        new Object[]{"Date", "Study Duration", "Break Duration", "XP Gained", "XP Deducted", "Net XP"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    final DefaultTableModel subjectAnalysisModel = new DefaultTableModel(new Object[]{"Subject", "Duration"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    final DefaultTableModel dayOfWeekAnalysisModel = new DefaultTableModel(new Object[]{"Day of Week", "Duration"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    final DefaultTableModel activityAnalysisModel = new DefaultTableModel(new Object[]{"Activity", "Duration", "Questions Solved", "Avg Time/Q"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    final DefaultTableModel revisionAnalysisModel = new DefaultTableModel(new Object[]{"Topic", "Duration"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    final DefaultTableModel questionsByTopicAnalysisModel = new DefaultTableModel(new Object[]{"Topic", "Duration", "Questions Solved", "Avg Time/Q"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    final DefaultTableModel testAnalysisModel = new DefaultTableModel(
        new Object[]{"Date", "Subject", "Test Type", "Topics Included", "Duration", "Asked", "Attempted", "Correct", "Accuracy", "Marks", "Score %", "Negative", "Avg Time/Q"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    final DefaultTableModel chapterAnalysisModel = new DefaultTableModel(new Object[]{"Subject - Chapter", "Duration"}, 0) {
        @Override
        public boolean isCellEditable(int row, int col) {
            return false;
        }
    };
    private final PieChartPanel subjectPieChart = new PieChartPanel();
    private final PieChartPanel activityPieChart = new PieChartPanel();
    private final HeatmapPanel heatmapPanel = new HeatmapPanel();
    private final WeeklyBarChartPanel weeklyBarChartPanel = new WeeklyBarChartPanel();
    private final DailyTimelinePanel dailyTimelinePanel = new DailyTimelinePanel();

    private final JComboBox<String> analysisPeriodCombo = new JComboBox<>(new String[]{
        "All Time", "Today", "Yesterday", "This Week", "Last 7 Days", "This Month", "Last 30 Days", "Custom Range..."
    });
    private JComboBox<String> questionsTopicFilterCombo;
    private JComboBox<String> questionsSubjectFilterCombo;
    private JComboBox<String> activitySubjectFilterCombo;
    private JComboBox<String> revisionSubjectFilterCombo;
    private JComboBox<String> testSubjectFilterCombo;
    private JComboBox<String> testTypeFilterCombo;
    private JComboBox<String> testTopicFilterCombo;
    private final JLabel testSummaryLabel = new JLabel("Tests Taken: 0 | Asked: 0 | Attempted: 0 | Correct: 0 | Accuracy: - | Marks: - | Neg: - | Avg Time/Q: -", SwingConstants.LEFT);
    private List<SessionRecord> displayedTestSessions = new ArrayList<>();
    private ScientificCalculator scientificCalculator;
    private final JLabel avgSessionLabel = new JLabel("Avg Duration: -", SwingConstants.CENTER);
    private final JLabel activeDayAvgLabel = new JLabel("Active Day Avg: -", SwingConstants.CENTER);
    private final JLabel mostActiveSubjectLabel = new JLabel("Most Active: -", SwingConstants.CENTER);
    private final JLabel studyEfficiencyLabel = new JLabel("Study Efficiency: -", SwingConstants.CENTER);
    private final JLabel midSessionBreakLabel = new JLabel("Mid-Session Breaks: -", SwingConstants.CENTER);

    // AI Assistant components
    private final JPanel aiCardPanel = new JPanel(new java.awt.CardLayout());
    private final JTextPane aiChatLogPane = new JTextPane();
    private final JTextField aiInputTextArea = new JTextField();
    private final ModernButton aiSendBtn = new ModernButton("Send");
    private final JLabel aiStatusLabel = new JLabel(" ", SwingConstants.LEFT);
    private final javax.swing.JPasswordField openRouterKeyField = new javax.swing.JPasswordField(30);
    private final StringBuilder aiChatHtmlBuilder = new StringBuilder();
    
    private static class ChatTurn {
        String role;
        String text;
        ChatTurn(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }
    private final List<ChatTurn> aiChatHistoryList = new ArrayList<>();

    private final JLabel goalProgressLabel = new JLabel("Today: 0 / 0 min (0%)", SwingConstants.CENTER);
    private final javax.swing.JProgressBar goalProgressBar = new javax.swing.JProgressBar(0, 100);
    private final JLabel streakLabel = new JLabel("Streak: 0 days 🔥 (Max: 0 🏆)", SwingConstants.CENTER);
    private javax.swing.border.TitledBorder timelineBorder;
    private JPanel stopwatchConfigPanel;
    private JPanel timerConfigPanel;
    private final Timer heartbeatTimer;
    private volatile boolean isCleanExitInProgress = false;

    public AppFrame() {
        setTitle("Time Logger");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(980, 680));
        setLocationRelativeTo(null);

        // Set window icon
        try {
            java.io.InputStream imgStream = AppFrame.class.getResourceAsStream("/com/timelogger/icon.png");
            if (imgStream != null) {
                javax.swing.ImageIcon icon = new javax.swing.ImageIcon(javax.imageio.ImageIO.read(imgStream));
                setIconImage(icon.getImage());
            }
        } catch (Exception ignored) {
        }

        this.subjects = new ArrayList<>(storageService.loadSubjects());
        subjects.forEach(subjectsListModel::addElement);

        this.stopwatchUiTimer = new Timer(100, e -> updateStopwatchDisplay());
        this.timerTick = new Timer(1000, e -> onTimerTick());

        setJMenuBar(createMenuBar());
        setLayout(new BorderLayout());
        add(createTabs(), BorderLayout.CENTER);

        refreshStopwatchSubjects();
        refreshQuestionTopicsDropdown();
        String initialQType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
        if (initialQType != null) {
            String subject = (String) stopwatchSubjectCombo.getSelectedItem();
            if (subject == null) subject = "";
            String lastDesc = storageService.loadLastQuestionDesc(initialQType, subject);
            selectOrAddQuestionDesc(lastDesc);
        }
        refreshRevisionTopicsDropdown();
        String initialSubject = (String) stopwatchSubjectCombo.getSelectedItem();
        if (initialSubject != null) {
            String lastRev = storageService.loadLastRevisionTopic(initialSubject);
            selectOrAddRevisionTopic(lastRev);
        }
        refreshTimerSubjects();
        refreshLogsSubjects();
        refreshSessionsTable();
        refreshExportAvailability();
        updateStopwatchButtons();
        updateTimerButtons();

        // Apply saved stopwatch display style (Digital or Analog Chronograph)
        setStopwatchDisplayStyle(storageService.loadStopwatchDisplayStyle());

        // Apply saved theme on startup
        updateTheme(ThemeManager.loadTheme());

        updateTargetDateCountdown();
        Timer targetCountdownTimer = new Timer(1000, e -> updateTargetDateCountdown());
        targetCountdownTimer.start();

        // 1-second live timer to sync active session with Analysis tab in real time
        Timer liveAnalysisSyncTimer = new Timer(1000, e -> {
            if (tabs != null && tabs.getSelectedIndex() == tabs.indexOfTab("Analysis")) {
                if (stopwatchRunning || timerRunning) {
                    refreshAnalysis();
                }
            }
        });
        liveAnalysisSyncTimer.start();

        initSystemTray();

        // Heartbeat timer every 5 seconds to persist active session state
        this.heartbeatTimer = new Timer(5000, e -> persistCurrentActiveSession());
        this.heartbeatTimer.start();

        // Register shutdown hook: if active session exists and exit wasn't clean, alert user of crash/preservation
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                if (stopwatchStarted || timerStarted) {
                    persistCurrentActiveSession();
                }
                if (storageService.hasActiveSessionState()) {
                    if (!isCleanExitInProgress) {
                        spawnWindowsNotification("TimeLogger Alert", "TimeLogger closed unexpectedly! Your active study session was safely preserved.", "warning");
                    }
                }
            } catch (Exception ignored) {}
            cleanupSystemTray();
        }));

        this.tabs.addChangeListener(e -> {
            int selectedIdx = tabs.getSelectedIndex();
            if (selectedIdx == tabs.indexOfTab("Analysis")) {
                refreshAnalysis();
            } else if (selectedIdx == tabs.indexOfTab("Insights")) {
                refreshInsights();
            } else if (selectedIdx == tabs.indexOfTab("Reminders")) {
                if (remindersPanel != null) {
                    remindersPanel.refreshView();
                }
            } else if (selectedIdx == tabs.indexOfTab("AI Assistant")) {
                showChatInterface();
            }
            
            if (selectedIdx != tabs.indexOfTab("Stopwatch")) {
                if (scientificCalculator != null && scientificCalculator.isVisible()) {
                    calcWasVisibleBeforeTabSwitch = true;
                    scientificCalculator.setVisible(false);
                }
            } else {
                if (calcWasVisibleBeforeTabSwitch && scientificCalculator != null) {
                    scientificCalculator.setVisible(true);
                    calcWasVisibleBeforeTabSwitch = false;
                }
            }
        });

        // Minimize memory footprint when minimized (normal taskbar behavior, no hide)
        this.addWindowStateListener(e -> {
            if ((e.getNewState() & JFrame.ICONIFIED) == JFrame.ICONIFIED) {
                System.gc();
            }
        });

        this.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                updateTimeLabelsFontSize();
            }
        });

        this.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                handleAppExit();
            }
            @Override
            public void windowIconified(java.awt.event.WindowEvent e) {
                if (scientificCalculator != null && scientificCalculator.isVisible()) {
                    calcWasVisibleBeforeMinimize = true;
                    scientificCalculator.setVisible(false);
                }
            }
            @Override
            public void windowDeiconified(java.awt.event.WindowEvent e) {
                if (calcWasVisibleBeforeMinimize && scientificCalculator != null) {
                    scientificCalculator.setVisible(true);
                    calcWasVisibleBeforeMinimize = false;
                }
            }
        });
        
        // Calculator button is always visible; opening is manual only
    }

    private void applyFontToContainer(java.awt.Container container, Font labelFont, Font controlFont) {
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof JLabel) {
                if (child != stopwatchSubjectLabel && child != stopwatchTimeLabel && child != timerTimeLabel
                    && child != stopwatchDetailLabel && child != stopwatchStatsLabel && child != stopwatchTargetCountdownLabel
                    && child != timerSubjectLabel && child != timerStatsLabel) {
                    child.setFont(labelFont);
                }
            } else if (child instanceof JComboBox || child instanceof JTextField || child instanceof JSpinner) {
                child.setFont(controlFont);
                int width = 150;
                FontMetrics fm = child.getFontMetrics(controlFont);

                if (child == stopwatchActivityField || child == stopwatchTestNameField) {
                    // Contracts for small text and expands dynamically with content
                    JTextField tf = (JTextField) child;
                    String text = tf.getText();
                    int textWidth = (text != null && !text.isEmpty()) ? fm.stringWidth(text) : 60;
                    width = Math.max(100, textWidth + 36);
                } else if (child == stopwatchQuestionTypeCombo || child == stopwatchTestTypeCombo) {
                    JComboBox<?> cb = (JComboBox<?>) child;
                    Object sel = cb.getSelectedItem();
                    int selWidth = (sel != null) ? fm.stringWidth(sel.toString()) : 70;
                    width = Math.max(100, selWidth + 48);
                } else if (child == stopwatchQuestionDescCombo || child == stopwatchRevisionTopicCombo) {
                    JComboBox<?> cb = (JComboBox<?>) child;
                    Object sel = cb.getSelectedItem();
                    int textWidth = (sel != null) ? fm.stringWidth(sel.toString()) : 60;
                    width = Math.max(100, textWidth + 48);
                } else if (child == stopwatchChapterField || child == stopwatchLectureField) {
                    JTextField tf = (JTextField) child;
                    String text = tf.getText();
                    int textWidth = (text != null && !text.isEmpty()) ? fm.stringWidth(text) : 20;
                    width = Math.max(45, textWidth + 24);
                } else if (child == stopwatchSubjectCombo || child == timerSubjectCombo) {
                    // Contraction when selected subject is small, expansion when large (no clipping)
                    JComboBox<?> cb = (JComboBox<?>) child;
                    Object sel = cb.getSelectedItem();
                    int selWidth = (sel != null) ? fm.stringWidth(sel.toString()) : 60;
                    width = Math.max(90, selWidth + 48);
                } else if (child == stopwatchActivityTypeCombo) {
                    JComboBox<?> cb = (JComboBox<?>) child;
                    Object sel = cb.getSelectedItem();
                    int selWidth = (sel != null) ? fm.stringWidth(sel.toString()) : 60;
                    width = Math.max(90, selWidth + 48);
                }
                
                child.setPreferredSize(new Dimension(width, 28));
            } else if (child instanceof java.awt.Container) {
                applyFontToContainer((java.awt.Container) child, labelFont, controlFont);
            }
        }

        // Check if bottomRow is too wide for card, and move stopwatchCalcBtn down to calcRow if needed
        adjustStopwatchCalculatorPosition();
    }

    private void adjustStopwatchCalculatorPosition() {
        if (stopwatchCard == null || stopwatchCalcBtn == null || stopwatchActivitySubPanel == null) {
            return;
        }
        // Calculate max available row space in the window before wrapping
        int maxRowSpace = Math.max(380, getWidth() - 100);
        int subPanelWidth = stopwatchActivitySubPanel.getPreferredSize().width;
        int calcBtnWidth = stopwatchCalcBtn.getPreferredSize().width;

        // If subpanel + calc button exceeds available space, move calc button down to its own row
        boolean shouldMoveDown = (subPanelWidth + calcBtnWidth + 40) > maxRowSpace;

        if (shouldMoveDown) {
            if (stopwatchCalcBtn.getParent() != stopwatchCalcRow) {
                stopwatchBottomRow.remove(stopwatchCalcBtn);
                stopwatchCalcRow.removeAll();
                stopwatchCalcRow.add(stopwatchCalcBtn);
                stopwatchCalcRow.setVisible(true);
                stopwatchCard.revalidate();
                stopwatchCard.repaint();
            }
        } else {
            if (stopwatchCalcBtn.getParent() != stopwatchBottomRow) {
                stopwatchCalcRow.removeAll();
                stopwatchCalcRow.setVisible(false);
                stopwatchBottomRow.add(stopwatchCalcBtn);
                stopwatchCard.revalidate();
                stopwatchCard.repaint();
            }
        }
    }

    private void updateTimeLabelsFontSize() {
        int w = getWidth();
        int h = getHeight();
        int size = Math.max(80, Math.min(w / 8, h / 4));
        Font f = new Font("Segoe UI", Font.BOLD, size);
        stopwatchTimeLabel.setFont(f);
        timerTimeLabel.setFont(f);

        int subjectLabelSize = Math.max(18, Math.min(w / 45, h / 26));
        Font subjFont = new Font("Segoe UI", Font.BOLD, subjectLabelSize);
        stopwatchSubjectLabel.setFont(subjFont);
        timerSubjectLabel.setFont(subjFont);

        int detailLabelSize = Math.max(13, Math.min(w / 60, h / 38));
        Font detailFont = new Font("Segoe UI", Font.PLAIN, detailLabelSize);
        stopwatchDetailLabel.setFont(detailFont);

        int statsLabelSize = Math.max(12, Math.min(w / 65, h / 42));
        Font statsFont = new Font("Segoe UI Semibold", Font.PLAIN, statsLabelSize);
        stopwatchStatsLabel.setFont(statsFont);
        timerStatsLabel.setFont(statsFont);

        int countdownLabelSize = Math.max(13, Math.min(w / 55, h / 36));
        stopwatchTargetCountdownLabel.setFont(new Font("Segoe UI Semibold", Font.PLAIN, countdownLabelSize));

        int dialSize = Math.min(800, Math.max(400, Math.min((int)(w * 0.55), (int)(h * 0.68))));
        chronographDialPanel.setPreferredSize(new Dimension(dialSize, dialSize));

        // Scale config font size
        int configSize = Math.max(12, Math.min(w / 70, h / 45));
        Font labelFont = new Font("SansSerif", Font.BOLD, configSize);
        Font controlFont = new Font("SansSerif", Font.PLAIN, configSize);

        if (stopwatchConfigPanel != null) {
            applyFontToContainer(stopwatchConfigPanel, labelFont, controlFont);
            stopwatchConfigPanel.revalidate();
            stopwatchConfigPanel.repaint();
        }
        if (timerConfigPanel != null) {
            applyFontToContainer(timerConfigPanel, labelFont, controlFont);
            timerConfigPanel.revalidate();
            timerConfigPanel.repaint();
        }
    }

    private JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();
        JMenu settingsMenu = new JMenu("Settings");
        JMenuItem subjectsMenuItem = new JMenuItem("Manage Subjects");
        subjectsMenuItem.addActionListener(e -> JOptionPane.showMessageDialog(this,
            "Use the Subjects tab to add/remove subjects.",
            "Subjects",
            JOptionPane.INFORMATION_MESSAGE));
        settingsMenu.add(subjectsMenuItem);
        
        JMenuItem goalMenuItem = new JMenuItem("Set Daily Goal");
        goalMenuItem.addActionListener(e -> promptSetDailyGoal());
        settingsMenu.add(goalMenuItem);

        JMenuItem studyDayMenuItem = new JMenuItem("Study Day Preferences");
        studyDayMenuItem.addActionListener(e -> showStudyDayPreferencesDialog());
        settingsMenu.add(studyDayMenuItem);

        settingsMenu.addSeparator();
        JMenuItem exitMenuItem = new JMenuItem("Exit");
        exitMenuItem.addActionListener(e -> handleAppExit());
        settingsMenu.add(exitMenuItem);

        menuBar.add(settingsMenu);

        JMenu themeMenu = new JMenu("Theme");
        JMenuItem lightItem = new JMenuItem("Light Mode");
        lightItem.addActionListener(e -> updateTheme(ThemeManager.AppTheme.LIGHT));
        JMenuItem darkItem = new JMenuItem("Dark Mode");
        darkItem.addActionListener(e -> updateTheme(ThemeManager.AppTheme.DARK));
        JMenuItem hcItem = new JMenuItem("High Contrast Mode");
        hcItem.addActionListener(e -> updateTheme(ThemeManager.AppTheme.HIGH_CONTRAST));
        themeMenu.add(lightItem);
        themeMenu.add(darkItem);
        themeMenu.add(hcItem);
        menuBar.add(themeMenu);

        JMenu helpMenu = new JMenu("Help");
        JMenuItem shortcutsMenuItem = new JMenuItem("Keyboard Shortcuts");
        shortcutsMenuItem.setAccelerator(KeyStroke.getKeyStroke("F1"));
        shortcutsMenuItem.addActionListener(e -> showShortcutsHelp());
        helpMenu.add(shortcutsMenuItem);
        menuBar.add(helpMenu);

        return menuBar;
    }

    private JTabbedPane createTabs() {
        this.tabs = new JTabbedPane();
        FluentTabbedPaneUI fluentUi = new FluentTabbedPaneUI();
        ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
        ThemeManager.AppTheme theme = ThemeManager.loadTheme();
        fluentUi.updateColors(colors, theme == ThemeManager.AppTheme.DARK || theme == ThemeManager.AppTheme.HIGH_CONTRAST);
        this.tabs.setUI(fluentUi);
        tabs.addTab("Stopwatch", createStopwatchPanel());
        tabs.addTab("Timer", createTimerPanel());
        tabs.addTab("Logs", createLogsPanel());
        tabs.addTab("Analysis", createAnalysisPanel());
        tabs.addTab("Insights", createInsightsPanel());
        this.remindersPanel = new RemindersPanel(storageService, reminderService);
        tabs.addTab("Reminders", remindersPanel);
        tabs.addTab("Subjects", createSubjectsPanel());
        tabs.addTab("AI Assistant", createAiAssistantPanel());

        // Connect reminder alerts to desktop notifications
        this.reminderService.setNotificationTrigger(item -> {
            String title = "Reminder: " + item.getTitle();
            String details = (item.getSubject() != null && !item.getSubject().isEmpty() ? "[" + item.getSubject() + "] " : "")
                    + (item.getNotes() != null && !item.getNotes().isEmpty() ? item.getNotes() : "Scheduled task is due now.");
            sendNotification(title, details, TrayIcon.MessageType.INFO);
            spawnWindowsNotification(title, details, "info");
        });

        return tabs;
    }

    private JPanel createStopwatchPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));

        stopwatchTimeLabel.setFont(new Font("Monospaced", Font.BOLD, 64));
        stopwatchSubjectLabel.setFont(new Font("SansSerif", Font.PLAIN, 18));

        stopwatchActivityField.setPreferredSize(new Dimension(300, 28));
        stopwatchQuestionDescCombo.setPreferredSize(new Dimension(300, 28));
        stopwatchQuestionTypeCombo.setPreferredSize(new Dimension(200, 28));
        stopwatchChapterField.setPreferredSize(new Dimension(50, 28));
        stopwatchLectureField.setPreferredSize(new Dimension(50, 28));
        stopwatchRevisionTopicCombo.setPreferredSize(new Dimension(300, 28));

        this.stopwatchCard = new ModernCardPanel(14);
        ModernCardPanel card = this.stopwatchCard;
        card.setLayout(new GridBagLayout());
        card.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 8, 5, 8);
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.CENTER;

        // Row 1: Subject (Left) and Activity Type (Right)
        JPanel topRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 0));
        topRow.setOpaque(false);

        stopwatchSubjectCaptionLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        topRow.add(stopwatchSubjectCaptionLabel);
        topRow.add(stopwatchSubjectCombo);
        stopwatchMultiSubjectBtn.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        stopwatchMultiSubjectBtn.setVisible(false);
        stopwatchMultiSubjectBtn.addActionListener(e -> showMultiSubjectPopup());
        topRow.add(stopwatchMultiSubjectBtn);

        JLabel actLabel = new JLabel("Activity:");
        actLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        topRow.add(actLabel);
        topRow.add(stopwatchActivityTypeCombo);

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0.0;
        card.add(topRow, gbc);

        // Row 2: Contextual parameters + Calculator Button
        stopwatchBottomRow.setOpaque(false);
        stopwatchCalcRow.setOpaque(false);

        stopwatchConfigPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        stopwatchConfigPanel.setOpaque(false);
        stopwatchConfigPanel.add(card);

        JPanel northPanel = new JPanel(new BorderLayout(0, 8));
        northPanel.setOpaque(false);

        JPanel countdownWrapper = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        countdownWrapper.setOpaque(false);
        countdownWrapper.add(stopwatchTargetCountdownLabel);
        northPanel.add(countdownWrapper, BorderLayout.NORTH);
        northPanel.add(stopwatchConfigPanel, BorderLayout.CENTER);

        JPanel config = northPanel;

        JPanel generalCard = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        generalCard.setOpaque(false);
        JLabel descLabel = new JLabel("Description:");
        descLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        generalCard.add(descLabel);
        generalCard.add(stopwatchActivityField);

        javax.swing.JPopupMenu autocompletePopup = new javax.swing.JPopupMenu();
        autocompletePopup.setFocusable(false);
        stopwatchActivityField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void updateAutocomplete() {
                String typed = stopwatchActivityField.getText().trim();
                if (typed.isEmpty()) {
                    autocompletePopup.setVisible(false);
                    return;
                }
                String subject = (String) stopwatchSubjectCombo.getSelectedItem();
                if (subject == null) {
                    autocompletePopup.setVisible(false);
                    return;
                }
                List<SessionRecord> allSessions = storageService.loadSessions();
                List<String> matches = allSessions.stream()
                    .filter(s -> s.getSubject().equalsIgnoreCase(subject) && s.getDescription() != null)
                    .map(SessionRecord::getDescription)
                    .filter(d -> !d.isEmpty() && d.toLowerCase().contains(typed.toLowerCase()))
                    .distinct()
                    .limit(5)
                    .collect(Collectors.toList());
                if (matches.isEmpty()) {
                    autocompletePopup.setVisible(false);
                    return;
                }
                autocompletePopup.removeAll();
                for (String m : matches) {
                    javax.swing.JMenuItem item = new javax.swing.JMenuItem(m);
                    item.addActionListener(e -> {
                        stopwatchActivityField.setText(m);
                        autocompletePopup.setVisible(false);
                    });
                    autocompletePopup.add(item);
                }
                if (stopwatchActivityField.isShowing()) {
                    autocompletePopup.show(stopwatchActivityField, 0, stopwatchActivityField.getHeight());
                }
            }
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                if (stopwatchActivityField.hasFocus()) {
                    javax.swing.SwingUtilities.invokeLater(this::updateAutocomplete);
                }
                javax.swing.SwingUtilities.invokeLater(() -> {
                    AppFrame.this.updateTimeLabelsFontSize();
                    AppFrame.this.updateStopwatchSessionDetails();
                });
            }
            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                if (stopwatchActivityField.hasFocus()) {
                    javax.swing.SwingUtilities.invokeLater(this::updateAutocomplete);
                }
                javax.swing.SwingUtilities.invokeLater(() -> {
                    AppFrame.this.updateTimeLabelsFontSize();
                    AppFrame.this.updateStopwatchSessionDetails();
                });
            }
            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                javax.swing.SwingUtilities.invokeLater(() -> {
                    AppFrame.this.updateTimeLabelsFontSize();
                    AppFrame.this.updateStopwatchSessionDetails();
                });
            }
        });

        final String[] lastSelectedRevisionTopic = {null};
        stopwatchRevisionTopicCombo.addActionListener(e -> {
            String selected = (String) stopwatchRevisionTopicCombo.getSelectedItem();
            if ("[Add Custom...]".equals(selected)) {
                String input = JOptionPane.showInputDialog(this, "Enter custom revision topic name:", "New Topic", JOptionPane.PLAIN_MESSAGE);
                if (input != null) {
                    input = input.trim();
                    if (!input.isEmpty() && !"[Add Custom...]".equals(input)) {
                        boolean exists = false;
                        for (int i = 0; i < stopwatchRevisionTopicCombo.getItemCount(); i++) {
                            if (input.equalsIgnoreCase(stopwatchRevisionTopicCombo.getItemAt(i))) {
                                stopwatchRevisionTopicCombo.setSelectedIndex(i);
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            int count = stopwatchRevisionTopicCombo.getItemCount();
                            stopwatchRevisionTopicCombo.insertItemAt(input, count - 1);
                            stopwatchRevisionTopicCombo.setSelectedItem(input);
                            saveCurrentRevisionTopics();
                        }
                    } else {
                        revertRevisionTopicSelection(lastSelectedRevisionTopic[0]);
                    }
                } else {
                    revertRevisionTopicSelection(lastSelectedRevisionTopic[0]);
                }
            } else {
                lastSelectedRevisionTopic[0] = selected;
            }
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
        });

        javax.swing.event.DocumentListener lecChListener = new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                javax.swing.SwingUtilities.invokeLater(AppFrame.this::updateStopwatchSessionDetails);
            }
            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                javax.swing.SwingUtilities.invokeLater(AppFrame.this::updateStopwatchSessionDetails);
            }
            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                javax.swing.SwingUtilities.invokeLater(AppFrame.this::updateStopwatchSessionDetails);
            }
        };
        stopwatchChapterField.getDocument().addDocumentListener(lecChListener);
        stopwatchChapterField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                javax.swing.SwingUtilities.invokeLater(() -> autoPopulateLectureForChapter(stopwatchChapterField.getText()));
            }
            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                javax.swing.SwingUtilities.invokeLater(() -> autoPopulateLectureForChapter(stopwatchChapterField.getText()));
            }
            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                javax.swing.SwingUtilities.invokeLater(() -> autoPopulateLectureForChapter(stopwatchChapterField.getText()));
            }
        });
        stopwatchLectureField.getDocument().addDocumentListener(lecChListener);

        JPanel questionsCard = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        questionsCard.setOpaque(false);
        JLabel qTypeLabel = new JLabel("Type:");
        qTypeLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        questionsCard.add(qTypeLabel);
        questionsCard.add(stopwatchQuestionTypeCombo);
        JLabel qDescLabel = new JLabel("Topic / Desc:");
        qDescLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        questionsCard.add(qDescLabel);
        questionsCard.add(stopwatchQuestionDescCombo);
        
        // Calculator button is placed neatly on the right of bottomRow
        stopwatchCalcBtn = new ModernButton("Calculator", ModernButton.ButtonStyle.STANDARD);
        stopwatchCalcBtn.setIcon(new CalculatorIcon());
        stopwatchCalcBtn.setIconTextGap(6);
        stopwatchCalcBtn.setFont(new Font("Segoe UI", Font.BOLD, 12));
        stopwatchCalcBtn.setPreferredSize(new Dimension(115, 28));
        stopwatchCalcBtn.addActionListener(e -> {
            if (scientificCalculator == null) {
                scientificCalculator = new ScientificCalculator(this);
            }
            scientificCalculator.setVisible(true);
        });

        JPanel lectureCard = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        lectureCard.setOpaque(false);
        JLabel chLabel = new JLabel("Chapter:");
        chLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lectureCard.add(chLabel);
        lectureCard.add(stopwatchChapterField);
        JLabel lecLabel = new JLabel("Lecture:");
        lecLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lectureCard.add(lecLabel);
        lectureCard.add(stopwatchLectureField);

        JPanel revisionCard = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        revisionCard.setOpaque(false);
        JLabel revLabel = new JLabel("Topic:");
        revLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        revisionCard.add(revLabel);
        revisionCard.add(stopwatchRevisionTopicCombo);

        JPanel testCard = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        testCard.setOpaque(false);
        JLabel testTypeLabel = new JLabel("Type:");
        testTypeLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        testCard.add(testTypeLabel);
        testCard.add(stopwatchTestTypeCombo);
        stopwatchTestNameLabel = new JLabel("Topics Included:");
        stopwatchTestNameLabel.setFont(new Font("Segoe UI", Font.BOLD, 12));
        testCard.add(stopwatchTestNameLabel);
        stopwatchTestNameField.setToolTipText("Comma-separated topics included in this test (e.g. Arrays, Trees)");
        testCard.add(stopwatchTestNameField);

        stopwatchTestTypeCombo.addActionListener(e -> {
            updateTestModeFields();
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
        });
        stopwatchTestNameField.getDocument().addDocumentListener(lecChListener);

        stopwatchActivitySubPanel.add(generalCard, "General");
        stopwatchActivitySubPanel.add(questionsCard, "Questions");
        stopwatchActivitySubPanel.add(lectureCard, "Lecture");
        stopwatchActivitySubPanel.add(revisionCard, "Revision");
        stopwatchActivitySubPanel.add(testCard, "Test");

        java.awt.CardLayout cardLayout = (java.awt.CardLayout) stopwatchActivitySubPanel.getLayout();
        stopwatchActivityTypeCombo.addActionListener(e -> {
            String selected = (String) stopwatchActivityTypeCombo.getSelectedItem();
            cardLayout.show(stopwatchActivitySubPanel, selected);
            if ("Lecture".equals(selected)) {
                autoPopulateNextLectureFields();
            }
            updateTestModeFields();
            stopwatchActivitySubPanel.revalidate();
            stopwatchActivitySubPanel.repaint();
            config.revalidate();
            config.repaint();
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
            // Calculator visibility is now manual; no auto-open/close on activity change
        });

        final String[] lastSelectedDesc = {null};
        stopwatchQuestionDescCombo.addActionListener(e -> {
            String selected = (String) stopwatchQuestionDescCombo.getSelectedItem();
            if ("[Add Custom...]".equals(selected)) {
                String input = JOptionPane.showInputDialog(this, "Enter custom topic name:", "New Topic", JOptionPane.PLAIN_MESSAGE);
                if (input != null) {
                    input = input.trim();
                    if (!input.isEmpty() && !"[Add Custom...]".equals(input)) {
                        boolean exists = false;
                        for (int i = 0; i < stopwatchQuestionDescCombo.getItemCount(); i++) {
                            if (input.equalsIgnoreCase(stopwatchQuestionDescCombo.getItemAt(i))) {
                                stopwatchQuestionDescCombo.setSelectedIndex(i);
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            int count = stopwatchQuestionDescCombo.getItemCount();
                            stopwatchQuestionDescCombo.insertItemAt(input, count - 1);
                            stopwatchQuestionDescCombo.setSelectedItem(input);
                            saveCurrentQuestionTopics();
                        }
                    } else {
                        revertQuestionDescSelection(lastSelectedDesc[0]);
                    }
                } else {
                    revertQuestionDescSelection(lastSelectedDesc[0]);
                }
            } else {
                lastSelectedDesc[0] = selected;
            }
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
        });

        stopwatchQuestionTypeCombo.addActionListener(e -> {
            String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
            if (qType != null) {
                refreshQuestionTopicsDropdown();
                String subject = (String) stopwatchSubjectCombo.getSelectedItem();
                if (subject == null) subject = "";
                String lastDesc = storageService.loadLastQuestionDesc(qType, subject);
                selectOrAddQuestionDesc(lastDesc);
            }
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
        });

        stopwatchSubjectCombo.addActionListener(e -> {
            String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
            if (qType != null) {
                refreshQuestionTopicsDropdown();
                String subject = (String) stopwatchSubjectCombo.getSelectedItem();
                if (subject == null) subject = "";
                String lastDesc = storageService.loadLastQuestionDesc(qType, subject);
                selectOrAddQuestionDesc(lastDesc);
            }
            refreshRevisionTopicsDropdown();
            String subject = (String) stopwatchSubjectCombo.getSelectedItem();
            if (subject != null) {
                String lastRev = storageService.loadLastRevisionTopic(subject);
                selectOrAddRevisionTopic(lastRev);
            }
            if ("Lecture".equals(stopwatchActivityTypeCombo.getSelectedItem())) {
                autoPopulateNextLectureFields();
            }
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
        });

        stopwatchBottomRow.add(stopwatchActivitySubPanel);
        stopwatchBottomRow.add(stopwatchCalcBtn);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0.0;
        card.add(stopwatchBottomRow, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0.0;
        card.add(stopwatchCalcRow, gbc);

        JPanel centerPanel = new JPanel(new GridBagLayout());
        ModernCardPanel heroCard = new ModernCardPanel(16);
        heroCard.setLayout(new GridBagLayout());
        heroCard.setBorder(BorderFactory.createEmptyBorder(10, 24, 10, 24));

        GridBagConstraints gbcHero = new GridBagConstraints();
        gbcHero.gridx = 0;
        gbcHero.gridy = 0;
        gbcHero.insets = new Insets(1, 0, 1, 0);
        gbcHero.anchor = GridBagConstraints.CENTER;
        heroCard.add(stopwatchSubjectLabel, gbcHero);

        gbcHero.gridy = 1;
        gbcHero.insets = new Insets(0, 0, 4, 0);
        heroCard.add(stopwatchDetailLabel, gbcHero);

        stopwatchCenterCard.setOpaque(false);
        stopwatchCenterCard.add(stopwatchTimeLabel, "DIGITAL");
        stopwatchCenterCard.add(chronographDialPanel, "ANALOG");

        gbcHero.gridy = 2;
        gbcHero.insets = new Insets(2, 0, 4, 0);
        heroCard.add(stopwatchCenterCard, gbcHero);

        gbcHero.gridy = 3;
        gbcHero.insets = new Insets(1, 0, 2, 0);
        heroCard.add(stopwatchStatsLabel, gbcHero);

        GridBagConstraints gbcCent = new GridBagConstraints();
        gbcCent.gridx = 0;
        gbcCent.gridy = 0;
        gbcCent.anchor = GridBagConstraints.CENTER;
        centerPanel.add(heroCard, gbcCent);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 10));
        stopwatchStartButton.addActionListener(e -> startStopwatch());
        stopwatchPauseResumeButton.addActionListener(e -> togglePauseStopwatch());
        stopwatchStopButton.addActionListener(e -> stopAndLogStopwatch());
        stopwatchResetButton.addActionListener(e -> resetStopwatch());
        stopwatchStyleToggleButton.addActionListener(e -> {
            boolean isCurrentlyAnalog = "ANALOG".equalsIgnoreCase(stopwatchStyle);
            setStopwatchDisplayStyle(isCurrentlyAnalog ? "DIGITAL" : "ANALOG");
        });

        stopwatchStartButton.setMnemonic('S');
        stopwatchPauseResumeButton.setMnemonic('P');
        stopwatchStopButton.setMnemonic('L');
        stopwatchResetButton.setMnemonic('R');

        controls.add(stopwatchStartButton);
        controls.add(stopwatchPauseResumeButton);
        controls.add(stopwatchStopButton);
        controls.add(stopwatchResetButton);
        controls.add(stopwatchStyleToggleButton);

        panel.add(config, BorderLayout.NORTH);
        panel.add(centerPanel, BorderLayout.CENTER);
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createTimerPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));

        timerTimeLabel.setFont(new Font("Monospaced", Font.BOLD, 64));

        ModernCardPanel timerCard = new ModernCardPanel(14);
        timerCard.setLayout(new FlowLayout(FlowLayout.CENTER, 14, 8));
        timerCard.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));

        JLabel tSubLabel = new JLabel("Subject:");
        tSubLabel.setFont(new Font("Segoe UI", Font.BOLD, 13));
        timerCard.add(tSubLabel);
        timerSubjectCombo.addActionListener(e -> updateTimerSessionDetails());
        timerCard.add(timerSubjectCombo);

        JLabel hLbl = new JLabel("Hours:");
        hLbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        timerCard.add(hLbl);
        timerCard.add(hoursSpinner);

        JLabel mLbl = new JLabel("Minutes:");
        mLbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        timerCard.add(mLbl);
        timerCard.add(minutesSpinner);

        JLabel sLbl = new JLabel("Seconds:");
        sLbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
        timerCard.add(sLbl);
        timerCard.add(secondsSpinner);

        timerConfigPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        timerConfigPanel.setOpaque(false);
        timerConfigPanel.add(timerCard);
        JPanel config = timerConfigPanel;

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 10));
        timerStartButton.addActionListener(e -> startTimer());
        timerPauseResumeButton.addActionListener(e -> togglePauseTimer());
        timerStopButton.addActionListener(e -> stopTimer());
        timerResetButton.addActionListener(e -> resetTimer());

        timerStartButton.setMnemonic('S');
        timerPauseResumeButton.setMnemonic('P');
        timerStopButton.setMnemonic('T');
        timerResetButton.setMnemonic('R');

        controls.add(timerStartButton);
        controls.add(timerPauseResumeButton);
        controls.add(timerStopButton);
        controls.add(timerResetButton);

        panel.add(config, BorderLayout.NORTH);

        JPanel centerPanel = new JPanel(new GridBagLayout());
        ModernCardPanel timerHeroCard = new ModernCardPanel(16);
        timerHeroCard.setLayout(new GridBagLayout());
        timerHeroCard.setBorder(BorderFactory.createEmptyBorder(20, 40, 20, 40));

        GridBagConstraints gbcHero = new GridBagConstraints();
        gbcHero.gridx = 0;
        gbcHero.gridy = 0;
        gbcHero.insets = new Insets(4, 0, 4, 0);
        gbcHero.anchor = GridBagConstraints.CENTER;
        timerHeroCard.add(timerSubjectLabel, gbcHero);

        gbcHero.gridy = 1;
        gbcHero.insets = new Insets(4, 0, 6, 0);
        timerHeroCard.add(timerTimeLabel, gbcHero);

        gbcHero.gridy = 2;
        gbcHero.insets = new Insets(4, 0, 4, 0);
        timerHeroCard.add(timerStatsLabel, gbcHero);

        GridBagConstraints gbcCent = new GridBagConstraints();
        gbcCent.gridx = 0;
        gbcCent.gridy = 0;
        gbcCent.anchor = GridBagConstraints.CENTER;
        centerPanel.add(timerHeroCard, gbcCent);

        panel.add(centerPanel, BorderLayout.CENTER);
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createLogsPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        // Filter Bar
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        filterBar.add(new JLabel("Subject:"));
        filterBar.add(logsSubjectFilterCombo);
        filterBar.add(new JLabel("Mode:"));
        filterBar.add(logsModeFilterCombo);
        filterBar.add(new JLabel("Date:"));
        filterBar.add(logsDateFilterCombo);
        filterBar.add(new JLabel("Search Activity:"));
        filterBar.add(logsSearchField);

        ModernButton clearFiltersBtn = new ModernButton("Clear Filters");
        clearFiltersBtn.addActionListener(e -> {
            logsSubjectFilterCombo.setSelectedIndex(0);
            logsModeFilterCombo.setSelectedIndex(0);
            if (logsDateFilterCombo != null) {
                // Remove custom date range items if any
                for (int i = 0; i < logsDateFilterCombo.getItemCount(); i++) {
                    String item = logsDateFilterCombo.getItemAt(i);
                    if (item != null && item.startsWith("Custom: ")) {
                        logsDateFilterCombo.removeItemAt(i);
                        break;
                    }
                }
                logsDateFilterCombo.setSelectedItem("All Dates");
            }
            logsSearchField.setText("");
            columnFilters.clear();
            if (logsTable.getRowSorter() != null) {
                logsTable.getRowSorter().setSortKeys(null);
            }
            refreshSessionsTable();
        });
        filterBar.add(clearFiltersBtn);

        // Add action listeners to trigger table refresh
        logsSubjectFilterCombo.addActionListener(e -> refreshSessionsTable());
        logsModeFilterCombo.addActionListener(e -> refreshSessionsTable());
        logsDateFilterCombo.addActionListener(e -> refreshSessionsTable());
        
        logsSearchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                refreshSessionsTable();
            }
            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                refreshSessionsTable();
            }
            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                refreshSessionsTable();
            }
        });

        panel.add(filterBar, BorderLayout.NORTH);

        logsTable = new JTable(sessionsTableModel);
        logsTable.setRowHeight(24);

        // TableRowSorter for Excel sorting
        javax.swing.table.TableRowSorter<DefaultTableModel> sorter = new javax.swing.table.TableRowSorter<>(sessionsTableModel);
        logsTable.setRowSorter(sorter);

        // Custom Header Renderer
        logsTable.getTableHeader().setDefaultRenderer(new FilterHeaderRenderer(logsTable.getTableHeader().getDefaultRenderer()));

        // MouseListener on table header to trigger popup or sort
        logsTable.getTableHeader().addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                int colIndex = logsTable.getTableHeader().columnAtPoint(e.getPoint());
                if (colIndex == -1) return;

                java.awt.Rectangle rect = logsTable.getTableHeader().getHeaderRect(colIndex);
                // Click on the rightmost 25 pixels
                if (e.getX() >= rect.x + rect.width - 25) {
                    showFilterPopup(colIndex, e.getComponent(), e.getX(), e.getY());
                    e.consume();
                }
            }
        });

        panel.add(new JScrollPane(logsTable), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(8, 8));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        ModernButton refreshButton = new ModernButton("Refresh");
        refreshButton.addActionListener(e -> refreshSessionsTable());

        ModernButton deleteSelectedButton = new ModernButton("Delete Selected");
        deleteSelectedButton.addActionListener(e -> {
            int selectedRow = logsTable.getSelectedRow();
            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(this,
                    "Please select a log entry to delete.",
                    "No Selection",
                    JOptionPane.WARNING_MESSAGE);
                return;
            }

            int modelRow = logsTable.convertRowIndexToModel(selectedRow);
            if (modelRow >= 0 && modelRow < displayedSessions.size()) {
                SessionRecord selectedSession = displayedSessions.get(modelRow);
                List<SessionRecord> allSessions = storageService.loadSessions();
                
                boolean removed = allSessions.removeIf(s -> 
                    s.getStartTime().equals(selectedSession.getStartTime()) &&
                    s.getSubject().equalsIgnoreCase(selectedSession.getSubject()) &&
                    s.getType() == selectedSession.getType()
                );
                
                if (removed) {
                    storageService.saveSessions(allSessions);
                    refreshSessionsTable();
                    refreshExportAvailability();
                    JOptionPane.showMessageDialog(this,
                        "Selected session log deleted.",
                        "Deleted",
                        JOptionPane.INFORMATION_MESSAGE);
                }
            }
        });

        ModernButton clearAllButton = new ModernButton("Clear All Logs");
        clearAllButton.addActionListener(e -> {
            int confirm = JOptionPane.showConfirmDialog(this,
                "Are you sure you want to clear all tracking history?\nThis action cannot be undone.",
                "Confirm Clear All",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);

            if (confirm == JOptionPane.YES_OPTION) {
                storageService.saveSessions(new ArrayList<>());
                refreshSessionsTable();
                refreshExportAvailability();
                JOptionPane.showMessageDialog(this,
                    "All session logs cleared.",
                    "Cleared",
                    JOptionPane.INFORMATION_MESSAGE);
            }
        });

        ModernButton resumeSelectedButton = new ModernButton("Resume Session");
        resumeSelectedButton.addActionListener(e -> {
            if (stopwatchStarted || timerStarted) {
                JOptionPane.showMessageDialog(this,
                    "A tracking session is currently active. Please stop and save or reset your current session before resuming a past log.",
                    "Session Active",
                    JOptionPane.WARNING_MESSAGE);
                return;
            }

            int selectedRow = logsTable.getSelectedRow();
            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(this,
                    "Please select a log entry to resume.",
                    "No Selection",
                    JOptionPane.WARNING_MESSAGE);
                return;
            }

            int modelRow = logsTable.convertRowIndexToModel(selectedRow);
            if (modelRow >= 0 && modelRow < displayedSessions.size()) {
                SessionRecord selectedSession = displayedSessions.get(modelRow);
                this.resumedSession = selectedSession;
                String subject = selectedSession.getSubject();
                
                // Add subject dynamically if it doesn't exist in current subjects
                if (subject != null && !subject.isBlank() && !subjects.contains(subject)) {
                    subjects.add(subject);
                    subjectsListModel.addElement(subject);
                    storageService.saveSubjects(subjects);
                    refreshStopwatchSubjects();
                    refreshTimerSubjects();
                    refreshLogsSubjects();
                }

                if (selectedSession.getType() == SessionRecord.SessionType.STOPWATCH) {
                    // Populate stopwatch fields
                    stopwatchSubject = subject;
                    LocalDateTime now = LocalDateTime.now();
                    java.time.Duration offlineGap = (selectedSession.getEndTime() != null && now.isAfter(selectedSession.getEndTime()))
                        ? java.time.Duration.between(selectedSession.getEndTime(), now)
                        : java.time.Duration.ZERO;
                    stopwatchSessionStart = selectedSession.getStartTime().plus(offlineGap);
                    stopwatchElapsedMillis = selectedSession.getDurationSeconds() * 1000;
                    stopwatchStarted = true;
                    stopwatchRunning = false;
                    currentSessionPauseCount = 0;

                    stopwatchSubjectCombo.setSelectedItem(subject);
                    String desc = selectedSession.getDescription() != null ? selectedSession.getDescription() : "";
                    applyStopwatchActivityDetail(desc);

                    updateStopwatchDisplay();
                    updateStopwatchButtons();
                    updateStopwatchSessionDetails();
                    
                    // Switch to Stopwatch tab
                    tabs.setSelectedIndex(0);
                } else if (selectedSession.getType() == SessionRecord.SessionType.TIMER) {
                    // Populate timer fields
                    timerSubjectCombo.setSelectedItem(subject);
                    
                    long totalSeconds = selectedSession.getDurationSeconds();
                    int hours = (int) (totalSeconds / 3600);
                    int minutes = (int) ((totalSeconds % 3600) / 60);
                    int seconds = (int) (totalSeconds % 60);
                    
                    hoursSpinner.setValue(hours);
                    minutesSpinner.setValue(minutes);
                    secondsSpinner.setValue(seconds);
                    
                    // Setup timer state for resumption but don't start running yet
                    timerTotalSeconds = totalSeconds;
                    timerRemainingSeconds = totalSeconds;
                    LocalDateTime now = LocalDateTime.now();
                    java.time.Duration offlineGap = (selectedSession.getEndTime() != null && now.isAfter(selectedSession.getEndTime()))
                        ? java.time.Duration.between(selectedSession.getEndTime(), now)
                        : java.time.Duration.ZERO;
                    timerSessionStart = selectedSession.getStartTime().plus(offlineGap);
                    timerStarted = true;
                    timerRunning = false;
                    currentSessionPauseCount = 0;
                    timerTimeLabel.setText(formatDuration(totalSeconds));
                    updateTimerButtons();
                    updateTimerSessionDetails();
                    
                    // Switch to Timer tab
                    tabs.setSelectedIndex(1);
                }
            }
        });

        exportWeeklyButton.addActionListener(e -> exportWeeklyReport());
        exportMonthlyButton.addActionListener(e -> exportMonthlyReport());

        ModernButton exportCustomButton = new ModernButton("Export Custom Range...");
        exportCustomButton.addActionListener(e -> exportCustomRangeReport());

        actions.add(refreshButton);
        actions.add(resumeSelectedButton);
        actions.add(deleteSelectedButton);
        actions.add(clearAllButton);
        actions.add(exportWeeklyButton);
        actions.add(exportMonthlyButton);
        actions.add(exportCustomButton);

        exportInfoLabel.setHorizontalAlignment(SwingConstants.LEFT);

        bottom.add(actions, BorderLayout.NORTH);
        bottom.add(exportInfoLabel, BorderLayout.SOUTH);

        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createSubjectsPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JList<String> subjectsList = new JList<>(subjectsListModel);
        panel.add(new JScrollPane(subjectsList), BorderLayout.CENTER);

        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBorder(BorderFactory.createTitledBorder("Manage Subjects"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.anchor = GridBagConstraints.WEST;

        JTextField subjectField = new JTextField(20);
        ModernButton addButton = new ModernButton("Add");
        ModernButton removeButton = new ModernButton("Remove Selected");

        formPanel.add(new JLabel("Subject"), gbc);
        gbc.gridx = 1;
        formPanel.add(subjectField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        formPanel.add(addButton, gbc);

        gbc.gridx = 1;
        formPanel.add(removeButton, gbc);

        addButton.addActionListener(e -> {
            String value = subjectField.getText().trim();
            if (value.isEmpty()) {
                return;
            }
            if (subjects.stream().anyMatch(existing -> existing.equalsIgnoreCase(value))) {
                JOptionPane.showMessageDialog(this, "Subject already exists.", "Info", JOptionPane.INFORMATION_MESSAGE);
                return;
            }

            subjects.add(value);
            subjects.sort(String::compareToIgnoreCase);
            persistSubjects();
            subjectField.setText("");
        });

        removeButton.addActionListener(e -> {
            String selected = subjectsList.getSelectedValue();
            if (selected == null) {
                return;
            }
            if (subjects.size() <= 1) {
                JOptionPane.showMessageDialog(this,
                    "At least one subject is required.",
                    "Cannot Remove",
                    JOptionPane.WARNING_MESSAGE);
                return;
            }

            subjects.removeIf(s -> s.equals(selected));
            persistSubjects();
        });

        panel.add(formPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createAnalysisPanel() {
        JPanel panel = new JPanel(new BorderLayout(16, 16));
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        // Top Filter Bar
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        JLabel filterLabel = new JLabel("Time Period:");
        filterLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        filterBar.add(filterLabel);
        filterBar.add(analysisPeriodCombo);
        analysisPeriodCombo.setSelectedItem("Today");
        analysisPeriodCombo.addActionListener(e -> refreshAnalysis());

        // Top Summary Panel
        JPanel goalCard = new JPanel(new java.awt.GridLayout(3, 1, 4, 4));
        goalCard.setBorder(BorderFactory.createTitledBorder("Daily Goal & Streaks"));

        goalProgressLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        streakLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));

        goalProgressBar.setStringPainted(true);

        JPanel progressPanel = new JPanel(new BorderLayout());
        progressPanel.setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        progressPanel.add(goalProgressBar, BorderLayout.CENTER);

        goalCard.add(goalProgressLabel);
        goalCard.add(progressPanel);
        goalCard.add(streakLabel);
        
        JPanel sessionsCard = new JPanel(new BorderLayout(4, 4));
        sessionsCard.setBorder(BorderFactory.createTitledBorder("Total Sessions"));
        
        sessionsFilterCombo = new JComboBox<>(new String[]{"All", "General", "Revision", "Questions", "Lecture", "Test"});
        sessionsFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        sessionsFilterCombo.addActionListener(e -> refreshAnalysis());
        
        JPanel filterComboPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        filterComboPanel.setOpaque(false);
        filterComboPanel.add(sessionsFilterCombo);
        sessionsCard.add(filterComboPanel, BorderLayout.NORTH);
        
        JPanel sessionsStatsPanel = new JPanel(new java.awt.GridLayout(3, 1, 2, 2));
        sessionsStatsPanel.setOpaque(false);
        
        totalSessionsValueLabel.setFont(new Font("SansSerif", Font.BOLD, 32));
        totalSessionsValueLabel.setHorizontalAlignment(SwingConstants.CENTER);
        sessionsStatsPanel.add(totalSessionsValueLabel);
        
        avgSessionLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        avgSessionLabel.setHorizontalAlignment(SwingConstants.CENTER);
        sessionsStatsPanel.add(avgSessionLabel);
        
        studyEfficiencyLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        studyEfficiencyLabel.setHorizontalAlignment(SwingConstants.CENTER);
        sessionsStatsPanel.add(studyEfficiencyLabel);
        
        sessionsCard.add(sessionsStatsPanel, BorderLayout.CENTER);
        
        JPanel durationCard = new JPanel(new java.awt.GridLayout(4, 1, 2, 2));
        durationCard.setBorder(BorderFactory.createTitledBorder("Total Duration"));
        totalDurationValueLabel.setFont(new Font("Monospaced", Font.BOLD, 28));
        totalDurationValueLabel.setHorizontalAlignment(SwingConstants.CENTER);
        durationCard.add(totalDurationValueLabel);
        activeDayAvgLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        activeDayAvgLabel.setHorizontalAlignment(SwingConstants.CENTER);
        durationCard.add(activeDayAvgLabel);
        mostActiveSubjectLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        mostActiveSubjectLabel.setHorizontalAlignment(SwingConstants.CENTER);
        durationCard.add(mostActiveSubjectLabel);
        midSessionBreakLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        midSessionBreakLabel.setHorizontalAlignment(SwingConstants.CENTER);
        durationCard.add(midSessionBreakLabel);

        JPanel chartCard = new JPanel(new BorderLayout(8, 8));
        chartCard.setBorder(BorderFactory.createTitledBorder("Subject Distribution"));
        chartCard.add(subjectPieChart, BorderLayout.CENTER);

        JPanel activityChartCard = new JPanel(new BorderLayout(8, 8));
        activityChartCard.setBorder(BorderFactory.createTitledBorder("Activity Distribution"));
        activityChartCard.add(activityPieChart, BorderLayout.CENTER);

        JTable subjectTable = new JTable(subjectAnalysisModel);
        subjectTable.setRowHeight(24);
        JPanel subjectCard = new JPanel(new BorderLayout(8, 8));
        subjectCard.setBorder(BorderFactory.createTitledBorder("By Subject (All Time)"));
        JScrollPane subjectScroll = new JScrollPane(subjectTable);
        subjectScroll.setPreferredSize(new Dimension(200, 300));
        subjectCard.add(subjectScroll, BorderLayout.CENTER);

        JTable chapterTable = new JTable(chapterAnalysisModel);
        chapterTable.setRowHeight(24);
        JPanel chapterCard = new JPanel(new BorderLayout(8, 8));
        chapterCard.setBorder(BorderFactory.createTitledBorder("By Chapter in Subject (All Time)"));
        JScrollPane chapterScroll = new JScrollPane(chapterTable);
        chapterScroll.setPreferredSize(new Dimension(200, 300));
        chapterCard.add(chapterScroll, BorderLayout.CENTER);

        JTable activityTable = new JTable(activityAnalysisModel);
        activityTable.setRowHeight(24);
        JPanel activityCard = new JPanel(new BorderLayout(8, 8));
        activityCard.setBorder(BorderFactory.createTitledBorder("By Activity"));
        
        JPanel activityFilterPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        activityFilterPanel.setOpaque(false);
        JLabel actSubLbl = new JLabel("Subject:");
        actSubLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        
        activitySubjectFilterCombo = new JComboBox<>();
        activitySubjectFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        activitySubjectFilterCombo.addActionListener(e -> refreshAnalysis());
        activityFilterPanel.add(actSubLbl);
        activityFilterPanel.add(activitySubjectFilterCombo);
        activityCard.add(activityFilterPanel, BorderLayout.NORTH);
        
        JScrollPane activityScroll = new JScrollPane(activityTable);
        activityScroll.setPreferredSize(new Dimension(200, 140));
        activityCard.add(activityScroll, BorderLayout.CENTER);

        JTable revisionTable = new JTable(revisionAnalysisModel);
        revisionTable.setRowHeight(24);
        JPanel revisionCard = new JPanel(new BorderLayout(8, 8));
        revisionCard.setBorder(BorderFactory.createTitledBorder("Revision by Topic"));
        
        JPanel revisionFilterPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        revisionFilterPanel.setOpaque(false);
        JLabel revSubLbl = new JLabel("Subject:");
        revSubLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        
        revisionSubjectFilterCombo = new JComboBox<>();
        revisionSubjectFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        revisionSubjectFilterCombo.addActionListener(e -> refreshAnalysis());
        revisionFilterPanel.add(revSubLbl);
        revisionFilterPanel.add(revisionSubjectFilterCombo);
        revisionCard.add(revisionFilterPanel, BorderLayout.NORTH);

        JScrollPane revisionScroll = new JScrollPane(revisionTable);
        revisionScroll.setPreferredSize(new Dimension(200, 140));
        revisionCard.add(revisionScroll, BorderLayout.CENTER);

        JTable questionsTopicTable = new JTable(questionsByTopicAnalysisModel);
        questionsTopicTable.setRowHeight(24);
        JPanel questionsTopicCard = new JPanel(new BorderLayout(8, 8));
        questionsTopicCard.setBorder(BorderFactory.createTitledBorder("Questions Solved by Topic"));
        
        JPanel filterHeaderPanel = new JPanel(new BorderLayout());
        filterHeaderPanel.setOpaque(false);
        
        // Subject Filter on Left
        JPanel leftFilterPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        leftFilterPanel.setOpaque(false);
        JLabel subFilterLbl = new JLabel("Subject:");
        subFilterLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        
        questionsSubjectFilterCombo = new JComboBox<>();
        questionsSubjectFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        questionsSubjectFilterCombo.addActionListener(e -> refreshAnalysis());
        leftFilterPanel.add(subFilterLbl);
        leftFilterPanel.add(questionsSubjectFilterCombo);
        filterHeaderPanel.add(leftFilterPanel, BorderLayout.WEST);
        
        // Question Type Filter on Right
        JPanel rightFilterPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        rightFilterPanel.setOpaque(false);
        JLabel typeFilterLbl = new JLabel("Type:");
        typeFilterLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        
        questionsTopicFilterCombo = new JComboBox<>(new String[]{
            "All (Practice & PYQ)",
            "Practice Book",
            "Previous Year"
        });
        questionsTopicFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        questionsTopicFilterCombo.addActionListener(e -> refreshAnalysis());
        rightFilterPanel.add(typeFilterLbl);
        rightFilterPanel.add(questionsTopicFilterCombo);
        filterHeaderPanel.add(rightFilterPanel, BorderLayout.EAST);
        
        questionsTopicCard.add(filterHeaderPanel, BorderLayout.NORTH);
        
        JScrollPane questionsTopicScroll = new JScrollPane(questionsTopicTable);
        questionsTopicScroll.setPreferredSize(new Dimension(200, 140));
        questionsTopicCard.add(questionsTopicScroll, BorderLayout.CENTER);

        // Separate Box: Test Series Performance (All Tests + Filters)
        JTable testTable = new JTable(testAnalysisModel);
        testTable.setRowHeight(24);
        JPanel testSeriesCard = new JPanel(new BorderLayout(8, 8));
        testSeriesCard.setBorder(BorderFactory.createTitledBorder("Test Series Performance"));

        JPanel testTopPanel = new JPanel(new BorderLayout(8, 4));
        testTopPanel.setOpaque(false);

        JPanel testFiltersBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        testFiltersBar.setOpaque(false);
        JLabel testSubLbl = new JLabel("Subject:");
        testSubLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        testSubjectFilterCombo = new JComboBox<>();
        testSubjectFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        testSubjectFilterCombo.addActionListener(e -> refreshAnalysis());
        testFiltersBar.add(testSubLbl);
        testFiltersBar.add(testSubjectFilterCombo);

        JLabel testTypLbl = new JLabel("Test Type:");
        testTypLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        testTypeFilterCombo = new JComboBox<>(new String[]{
            "All Tests", "Weekly Test", "Topic-wise Test", "Subject-wise Test", "Multi-Subject Test", "Full-Length Mock"
        });
        testTypeFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        testTypeFilterCombo.addActionListener(e -> refreshAnalysis());
        testFiltersBar.add(testTypLbl);
        testFiltersBar.add(testTypeFilterCombo);

        JLabel testTopicLbl = new JLabel("Topic:");
        testTopicLbl.setFont(new Font("SansSerif", Font.PLAIN, 11));
        testTopicFilterCombo = new JComboBox<>(new String[]{"All Topics"});
        testTopicFilterCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        testTopicFilterCombo.addActionListener(e -> refreshAnalysis());
        testFiltersBar.add(testTopicLbl);
        testFiltersBar.add(testTopicFilterCombo);

        testSummaryLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        testTopPanel.add(testFiltersBar, BorderLayout.WEST);
        testTopPanel.add(testSummaryLabel, BorderLayout.EAST);
        testSeriesCard.add(testTopPanel, BorderLayout.NORTH);

        JScrollPane testScroll = new JScrollPane(testTable);
        testScroll.setPreferredSize(new Dimension(600, 160));
        testSeriesCard.add(testScroll, BorderLayout.CENTER);

        JPanel dayOfWeekCard = new JPanel(new BorderLayout(8, 8));
        dayOfWeekCard.setBorder(BorderFactory.createTitledBorder("By Day of Week (Last 7 Days)"));
        dayOfWeekCard.add(weeklyBarChartPanel, BorderLayout.CENTER);

        JPanel timelineCard = new JPanel(new BorderLayout(8, 8));
        timelineBorder = BorderFactory.createTitledBorder("Today's Session Timeline");
        timelineCard.setBorder(timelineBorder);
        timelineCard.add(dailyTimelinePanel, BorderLayout.CENTER);

        JPanel heatmapCard = new JPanel(new BorderLayout(8, 8));
        heatmapCard.setBorder(BorderFactory.createTitledBorder("Activity Heatmap"));
        heatmapCard.add(heatmapPanel, BorderLayout.CENTER);

        JPanel xpCard = new JPanel(new java.awt.GridLayout(4, 1, 2, 2));
        xpCard.setBorder(BorderFactory.createTitledBorder("Cognitive XP"));
        xpValueLabel.setFont(new Font("SansSerif", Font.BOLD, 32));
        xpValueLabel.setHorizontalAlignment(SwingConstants.CENTER);
        xpCard.add(xpValueLabel);
        xpBreakdownLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        xpBreakdownLabel.setHorizontalAlignment(SwingConstants.CENTER);
        xpCard.add(xpBreakdownLabel);
        xpAnalyticsLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        xpAnalyticsLabel.setHorizontalAlignment(SwingConstants.CENTER);
        xpCard.add(xpAnalyticsLabel);
        xpRateLabel.setFont(new Font("SansSerif", Font.PLAIN, 10));
        xpRateLabel.setHorizontalAlignment(SwingConstants.CENTER);
        xpRateLabel.setText("1 XP/min study | -0.25 XP/min break");
        xpCard.add(xpRateLabel);

        JTable dailyXpTable = new JTable(dailyXpAnalysisModel);
        dailyXpTable.setRowHeight(24);
        JPanel dailyXpCard = new JPanel(new BorderLayout(8, 8));
        dailyXpCard.setBorder(BorderFactory.createTitledBorder("Daily XP Ledger & Comparison"));
        JScrollPane dailyXpScroll = new JScrollPane(dailyXpTable);
        dailyXpScroll.setPreferredSize(new Dimension(200, 180));
        dailyXpCard.add(dailyXpScroll, BorderLayout.CENTER);

        // Bottom Controls
        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        ModernButton exportAnalysisBtn = new ModernButton("Export Current View");
        exportAnalysisBtn.addActionListener(e -> exportCurrentAnalysisView());
        bottomPanel.add(exportAnalysisBtn);
        ModernButton refreshBtn = new ModernButton("Refresh Analysis");
        refreshBtn.addActionListener(e -> refreshAnalysis());
        bottomPanel.add(refreshBtn);

        // Bento Box Layout Setup using GridBagLayout
        JPanel mainContent = new JPanel(new GridBagLayout());
        mainContent.setOpaque(false);
        mainContent.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.BOTH;
        gbc.insets = new java.awt.Insets(8, 8, 8, 8);

        // Row 0: Goal, Sessions, Duration, XP (all 1x1)
        gbc.gridy = 0;
        gbc.weighty = 0.0;

        gbc.gridx = 0; gbc.gridwidth = 1; gbc.gridheight = 1; gbc.weightx = 1.0;
        mainContent.add(goalCard, gbc);

        gbc.gridx = 1; gbc.gridwidth = 1; gbc.gridheight = 1; gbc.weightx = 1.0;
        mainContent.add(sessionsCard, gbc);

        gbc.gridx = 2; gbc.gridwidth = 1; gbc.gridheight = 1; gbc.weightx = 1.0;
        mainContent.add(durationCard, gbc);

        gbc.gridx = 3; gbc.gridwidth = 1; gbc.gridheight = 1; gbc.weightx = 1.0;
        mainContent.add(xpCard, gbc);

        // Row 1: Pie Chart (starts Col 0, spans 2 Cols and 2 Rows)
        gbc.gridy = 1;
        gbc.gridx = 0; gbc.gridwidth = 2; gbc.gridheight = 2; gbc.weightx = 2.0; gbc.weighty = 1.0;
        mainContent.add(chartCard, gbc);

        // Row 1: By Subject (starts Col 2, spans 1 Col and 2 Rows)
        gbc.gridx = 2; gbc.gridwidth = 1; gbc.gridheight = 2; gbc.weightx = 1.0; gbc.weighty = 1.0;
        mainContent.add(subjectCard, gbc);

        // Row 1: By Chapter (starts Col 3, spans 1 Col and 2 Rows)
        gbc.gridx = 3; gbc.gridwidth = 1; gbc.gridheight = 2; gbc.weightx = 1.0; gbc.weighty = 1.0;
        mainContent.add(chapterCard, gbc);

        // Row 3: Activity Distribution Pie Chart (Col 0-1) & By Activity Table (Col 2-3)
        gbc.gridy = 3; gbc.gridheight = 1; gbc.weighty = 0.7;

        gbc.gridx = 0; gbc.gridwidth = 2; gbc.weightx = 2.0;
        mainContent.add(activityChartCard, gbc);

        gbc.gridx = 2; gbc.gridwidth = 2; gbc.weightx = 2.0;
        mainContent.add(activityCard, gbc);

        // Row 4: Questions Solved by Topic (Col 0-2), Revision by Topic (Col 3)
        gbc.gridy = 4; gbc.gridheight = 1; gbc.weighty = 0.5;

        gbc.gridx = 0; gbc.gridwidth = 3; gbc.weightx = 3.0;
        mainContent.add(questionsTopicCard, gbc);

        gbc.gridx = 3; gbc.gridwidth = 1; gbc.weightx = 1.0;
        mainContent.add(revisionCard, gbc);

        // Row 5: Test Series Performance (Spans all 4 columns, 1 row)
        gbc.gridy = 5;
        gbc.gridx = 0; gbc.gridwidth = 4; gbc.gridheight = 1; gbc.weightx = 1.0; gbc.weighty = 0.4;
        mainContent.add(testSeriesCard, gbc);

        // Row 6: By Day of Week (Spans all 4 columns, 1 row)
        gbc.gridy = 6;
        gbc.gridx = 0; gbc.gridwidth = 4; gbc.gridheight = 1; gbc.weightx = 1.0; gbc.weighty = 0.0;
        mainContent.add(dayOfWeekCard, gbc);

        // Row 7: Daily Session Timeline (Spans all 4 columns, 1 row)
        gbc.gridy = 7;
        gbc.gridx = 0; gbc.gridwidth = 4; gbc.gridheight = 1; gbc.weightx = 1.0; gbc.weighty = 0.0;
        mainContent.add(timelineCard, gbc);

        // Row 8: Left: Activity Heatmap (starts Col 0, spans 1 Col), Right: Daily XP Ledger (starts Col 1, spans 3 Cols)
        gbc.gridy = 8;
        gbc.gridheight = 1; gbc.weighty = 0.5;
        
        gbc.gridx = 0; gbc.gridwidth = 1; gbc.weightx = 1.0;
        mainContent.add(heatmapCard, gbc);
        
        gbc.gridx = 1; gbc.gridwidth = 3; gbc.weightx = 3.0;
        mainContent.add(dailyXpCard, gbc);

        // Wrap the bento grid in a scroll pane to support smaller screens
        JScrollPane scrollPane = new JScrollPane(mainContent);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);

        panel.add(filterBar, BorderLayout.NORTH);
        panel.add(scrollPane, BorderLayout.CENTER);
        panel.add(bottomPanel, BorderLayout.SOUTH);

        // Add double-click listeners to analysis JTables to drill down to session lists
        addTableDoubleClickListener(subjectTable, row -> {
            String subjectName = (String) subjectAnalysisModel.getValueAt(row, 0);
            List<SessionRecord> rawSessionsList = getSessionsForAnalysis();
            List<SessionRecord> filtered = rawSessionsList.stream()
                .filter(s -> s.getSubject().equalsIgnoreCase(subjectName))
                .collect(Collectors.toList());
            showSessionsDialog("Sessions for Subject: " + subjectName, filtered);
        });

        addTableDoubleClickListener(chapterTable, row -> {
            String rowKey = (String) chapterAnalysisModel.getValueAt(row, 0);
            List<SessionRecord> rawSessionsList = getSessionsForAnalysis();
            List<SessionRecord> filtered = rawSessionsList.stream()
                .filter(s -> {
                    String desc = s.getDescription() != null ? s.getDescription() : "";
                    if (!desc.startsWith("Lecture: ")) return false;
                    String chName = "Unknown Chapter";
                    int chStart = desc.indexOf("Ch ");
                    if (chStart != -1) {
                        int commaIndex = desc.indexOf(",", chStart);
                        if (commaIndex != -1) {
                            chName = desc.substring(chStart, commaIndex).trim();
                        } else {
                            chName = desc.substring(chStart).trim();
                        }
                    }
                    String key = s.getSubject() + " - " + chName;
                    return key.equalsIgnoreCase(rowKey);
                })
                .collect(Collectors.toList());
            showSessionsDialog("Sessions for Chapter: " + rowKey, filtered);
        });

        addTableDoubleClickListener(activityTable, row -> {
            String activityType = (String) activityAnalysisModel.getValueAt(row, 0);
            String activitySubjectFilter = "All Subjects";
            if (activitySubjectFilterCombo != null) {
                activitySubjectFilter = (String) activitySubjectFilterCombo.getSelectedItem();
                if (activitySubjectFilter == null) activitySubjectFilter = "All Subjects";
            }
            final String finalSub = activitySubjectFilter;
            
            List<SessionRecord> periodSessions = getFilteredSessionsForPeriod((String) analysisPeriodCombo.getSelectedItem());
            List<SessionRecord> filtered = periodSessions.stream()
                .filter(s -> {
                    if (!"All Subjects".equals(finalSub) && !s.getSubject().equalsIgnoreCase(finalSub)) {
                        return false;
                    }
                    String desc = s.getDescription() != null ? s.getDescription() : "";
                    if (activityType.equals("DPP Questions")) {
                        return desc.startsWith("Questions: ") && desc.substring("Questions: ".length()).startsWith("DPP Questions");
                    } else if (activityType.equals("Practice Book Questions")) {
                        return desc.startsWith("Questions: ") && desc.substring("Questions: ".length()).startsWith("Practice Book Questions");
                    } else if (activityType.equals("Previous Year Questions")) {
                        return desc.startsWith("Questions: ") && desc.substring("Questions: ".length()).startsWith("Previous Year Questions");
                    } else if (activityType.equals("Revision (Total)")) {
                        return desc.startsWith("Revision: ");
                    } else if (activityType.equals("Test Series")) {
                        return desc.startsWith("Test: ");
                    } else if (activityType.equals("General / Other")) {
                        return !desc.startsWith("Questions: ") && !desc.startsWith("Revision: ") && !desc.startsWith("Lecture: ") && !desc.startsWith("Test: ");
                    }
                    return false;
                })
                .collect(Collectors.toList());
            showSessionsDialog("Sessions for Activity: " + activityType, filtered);
        });

        addTableDoubleClickListener(revisionTable, row -> {
            String topicName = (String) revisionAnalysisModel.getValueAt(row, 0);
            String revisionSubjectFilter = "All Subjects";
            if (revisionSubjectFilterCombo != null) {
                revisionSubjectFilter = (String) revisionSubjectFilterCombo.getSelectedItem();
                if (revisionSubjectFilter == null) revisionSubjectFilter = "All Subjects";
            }
            final String finalSub = revisionSubjectFilter;
            
            List<SessionRecord> periodSessions = getFilteredSessionsForPeriod((String) analysisPeriodCombo.getSelectedItem());
            List<SessionRecord> filtered = periodSessions.stream()
                .filter(s -> {
                    if (!"All Subjects".equals(finalSub) && !s.getSubject().equalsIgnoreCase(finalSub)) {
                        return false;
                    }
                    String desc = s.getDescription() != null ? s.getDescription() : "";
                    if (!desc.startsWith("Revision: ")) return false;
                    String topic = desc.substring("Revision: ".length()).trim();
                    if (topic.isEmpty()) topic = "General/Unnamed";
                    return topic.equalsIgnoreCase(topicName);
                })
                .collect(Collectors.toList());
            showSessionsDialog("Sessions for Revision Topic: " + topicName, filtered);
        });

        addTableDoubleClickListener(questionsTopicTable, row -> {
            String topicName = (String) questionsByTopicAnalysisModel.getValueAt(row, 0);
            String questionsSubjectFilter = "All Subjects";
            if (questionsSubjectFilterCombo != null) {
                questionsSubjectFilter = (String) questionsSubjectFilterCombo.getSelectedItem();
                if (questionsSubjectFilter == null) questionsSubjectFilter = "All Subjects";
            }
            final String finalSub = questionsSubjectFilter;
            
            String topicFilter = "All (Practice & PYQ)";
            if (questionsTopicFilterCombo != null) {
                topicFilter = (String) questionsTopicFilterCombo.getSelectedItem();
                if (topicFilter == null) topicFilter = "All (Practice & PYQ)";
            }
            final String finalType = topicFilter;
            
            List<SessionRecord> periodSessions = getFilteredSessionsForPeriod((String) analysisPeriodCombo.getSelectedItem());
            List<SessionRecord> filtered = periodSessions.stream()
                .filter(s -> {
                    if (!"All Subjects".equals(finalSub) && !s.getSubject().equalsIgnoreCase(finalSub)) {
                        return false;
                    }
                    String desc = s.getDescription() != null ? s.getDescription() : "";
                    if (!desc.startsWith("Questions: ")) return false;
                    
                    String qType = desc.substring("Questions: ".length());
                    boolean includeType = false;
                    if ("All (Practice & PYQ)".equals(finalType)) {
                        includeType = qType.startsWith("Practice Book Questions") || qType.startsWith("Previous Year Questions");
                    } else if ("Practice Book".equals(finalType)) {
                        includeType = qType.startsWith("Practice Book Questions");
                    } else if ("Previous Year".equals(finalType)) {
                        includeType = qType.startsWith("Previous Year Questions");
                    }
                    if (!includeType) return false;
                    
                    String content = desc.substring("Questions: ".length());
                    int solvedIdx = content.indexOf(" (Solved:");
                    if (solvedIdx != -1) {
                        content = content.substring(0, solvedIdx);
                    }
                    String qDesc = "";
                    int commaIdx = content.indexOf(',');
                    if (commaIdx != -1) {
                        qDesc = content.substring(commaIdx + 1).trim();
                    }
                    if (qDesc.isEmpty()) {
                        qDesc = "General / Unnamed";
                    }
                    return qDesc.equalsIgnoreCase(topicName);
                })
                .collect(Collectors.toList());
            showSessionsDialog("Sessions for Question Topic: " + topicName, filtered);
        });

        addTableDoubleClickListener(testTable, row -> {
            if (row >= 0 && row < displayedTestSessions.size()) {
                SessionRecord s = displayedTestSessions.get(row);
                showSessionsDialog("Test Session Details: " + s.getSubject(), java.util.Collections.singletonList(s));
            }
        });

        addTableDoubleClickListener(dailyXpTable, row -> {
            String dateStr = (String) dailyXpAnalysisModel.getValueAt(row, 0);
            int parenIdx = dateStr.indexOf(" (");
            if (parenIdx != -1) {
                dateStr = dateStr.substring(0, parenIdx);
            }
            java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);
            LocalDate targetDate;
            try {
                targetDate = LocalDate.parse(dateStr, formatter);
            } catch (Exception ex) {
                return;
            }
            List<SessionRecord> rawSessionsList = getSessionsForAnalysis();
            final LocalDate finalTargetDate = targetDate;
            List<SessionRecord> filtered = rawSessionsList.stream()
                .filter(s -> studyDayService.allocateSession(s).stream()
                    .anyMatch(a -> a.getStudyDate().equals(finalTargetDate)))
                .collect(Collectors.toList());
            showSessionsDialog("Sessions for " + dateStr, filtered);
        });

        return panel;
    }

    private String getCurrentStopwatchActivityDetail() {
        String activityType = (String) stopwatchActivityTypeCombo.getSelectedItem();
        if (activityType == null) activityType = "General";
        if ("General".equals(activityType)) {
            return stopwatchActivityField.getText().trim();
        } else if ("Questions".equals(activityType)) {
            String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
            Object selectedObj = stopwatchQuestionDescCombo.getSelectedItem();
            String qDesc = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : selectedObj.toString().trim();
            return "Questions: " + (qType != null ? qType : "Questions") + (qDesc.isEmpty() ? "" : ", " + qDesc);
        } else if ("Lecture".equals(activityType)) {
            String ch = stopwatchChapterField.getText().trim();
            String lec = stopwatchLectureField.getText().trim();
            return "Lecture: Ch " + ch + ", Lec " + lec;
        } else if ("Revision".equals(activityType)) {
            Object selectedObj = stopwatchRevisionTopicCombo.getSelectedItem();
            String topic = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : selectedObj.toString().trim();
            return "Revision: " + topic;
        } else if ("Test".equals(activityType)) {
            String testType = (String) stopwatchTestTypeCombo.getSelectedItem();
            if (testType == null) testType = "Topic-wise Test";
            String testName = getEffectiveStopwatchTestTopics();
            return "Test: " + testType + (testName.isEmpty() ? "" : ", " + testName);
        }
        return "";
    }

    private boolean isMultiSubjectTestMode() {
        if (!"Test".equals(stopwatchActivityTypeCombo.getSelectedItem())) return false;
        String testType = (String) stopwatchTestTypeCombo.getSelectedItem();
        return "Multi-Subject Test".equals(testType) || "Full-Length Mock".equals(testType);
    }

    private boolean isSubjectWiseTestMode() {
        return "Test".equals(stopwatchActivityTypeCombo.getSelectedItem())
            && "Subject-wise Test".equals(stopwatchTestTypeCombo.getSelectedItem());
    }

    private void updateTestModeFields() {
        boolean isTest = "Test".equals(stopwatchActivityTypeCombo.getSelectedItem());
        boolean isSubjectWise = isSubjectWiseTestMode();
        boolean isMulti = isMultiSubjectTestMode();
        String testType = (String) stopwatchTestTypeCombo.getSelectedItem();

        if (stopwatchTestNameLabel != null) {
            stopwatchTestNameLabel.setVisible(!isSubjectWise);
        }
        stopwatchTestNameField.setVisible(!isSubjectWise);

        if (isMulti) {
            if ("Full-Length Mock".equals(testType) && selectedMultiSubjects.isEmpty()) {
                selectedMultiSubjects.addAll(subjects);
            }
            stopwatchSubjectCaptionLabel.setText("Subjects:");
            stopwatchSubjectCombo.setVisible(false);
            stopwatchMultiSubjectBtn.setVisible(true);
            updateMultiSubjectButtonText();
        } else {
            stopwatchSubjectCaptionLabel.setText("Subject:");
            stopwatchSubjectCombo.setVisible(true);
            stopwatchMultiSubjectBtn.setVisible(false);
        }

        if (stopwatchSubjectCaptionLabel.getParent() != null) {
            stopwatchSubjectCaptionLabel.getParent().revalidate();
            stopwatchSubjectCaptionLabel.getParent().repaint();
        }
        if (stopwatchTestNameField.getParent() != null) {
            stopwatchTestNameField.getParent().revalidate();
            stopwatchTestNameField.getParent().repaint();
        }
    }

    private void showMultiSubjectPopup() {
        javax.swing.JPopupMenu popup = new javax.swing.JPopupMenu();
        javax.swing.JMenuItem selectAllItem = new javax.swing.JMenuItem("Select All");
        selectAllItem.addActionListener(e -> {
            selectedMultiSubjects.clear();
            selectedMultiSubjects.addAll(subjects);
            updateMultiSubjectButtonText();
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
        });
        javax.swing.JMenuItem clearItem = new javax.swing.JMenuItem("Clear Selection");
        clearItem.addActionListener(e -> {
            selectedMultiSubjects.clear();
            updateMultiSubjectButtonText();
            updateTimeLabelsFontSize();
            updateStopwatchSessionDetails();
        });
        popup.add(selectAllItem);
        popup.add(clearItem);
        popup.addSeparator();

        for (String sub : subjects) {
            javax.swing.JCheckBoxMenuItem cb = new javax.swing.JCheckBoxMenuItem(sub, selectedMultiSubjects.contains(sub));
            cb.addActionListener(e -> {
                if (cb.isSelected()) {
                    selectedMultiSubjects.add(sub);
                } else {
                    selectedMultiSubjects.remove(sub);
                }
                updateMultiSubjectButtonText();
                updateTimeLabelsFontSize();
                updateStopwatchSessionDetails();
            });
            popup.add(cb);
        }
        popup.show(stopwatchMultiSubjectBtn, 0, stopwatchMultiSubjectBtn.getHeight());
    }

    private void updateMultiSubjectButtonText() {
        selectedMultiSubjects.retainAll(subjects);
        if (selectedMultiSubjects.isEmpty()) {
            stopwatchMultiSubjectBtn.setText("Select Subjects...");
        } else if (!subjects.isEmpty() && selectedMultiSubjects.size() == subjects.size() && subjects.size() > 1) {
            stopwatchMultiSubjectBtn.setText("All Subjects (" + subjects.size() + ")");
        } else if (selectedMultiSubjects.size() <= 2) {
            stopwatchMultiSubjectBtn.setText(String.join(", ", selectedMultiSubjects));
        } else {
            java.util.Iterator<String> it = selectedMultiSubjects.iterator();
            String first = it.next();
            stopwatchMultiSubjectBtn.setText(first + " +" + (selectedMultiSubjects.size() - 1) + " more");
        }
    }

    private void setMultiSubjectsFromString(String subjectStr) {
        selectedMultiSubjects.clear();
        if (subjectStr == null || subjectStr.isBlank()) return;
        if ("All Subjects".equalsIgnoreCase(subjectStr.trim())) {
            selectedMultiSubjects.addAll(subjects);
            return;
        }
        for (String part : subjectStr.split(",")) {
            String trimmed = part.trim();
            for (String s : subjects) {
                if (s.equalsIgnoreCase(trimmed)) {
                    selectedMultiSubjects.add(s);
                }
            }
        }
    }

    private String getEffectiveStopwatchSubject() {
        if (isMultiSubjectTestMode()) {
            selectedMultiSubjects.retainAll(subjects);
            if (selectedMultiSubjects.isEmpty()) return "";
            if (!subjects.isEmpty() && selectedMultiSubjects.size() == subjects.size() && subjects.size() > 1) {
                return "All Subjects";
            }
            return String.join(", ", selectedMultiSubjects);
        }
        String single = (String) stopwatchSubjectCombo.getSelectedItem();
        return single != null ? single : "";
    }

    private String getEffectiveStopwatchTestTopics() {
        if (isSubjectWiseTestMode()) {
            return "";
        }
        return stopwatchTestNameField.getText().trim();
    }

    private static class TestMetrics {
        int asked;
        int attempted;
        int correct;
        double totalMarks;
        double obtainedMarks;
        double negativeMarks;
        boolean hasMarks;
    }

    private static TestMetrics parseTestMetricsFull(String desc) {
        TestMetrics tm = new TestMetrics();
        if (desc == null) return tm;
        try {
            java.util.regex.Matcher mAsked = java.util.regex.Pattern.compile("Asked:\\s*(\\d+)").matcher(desc);
            if (mAsked.find()) tm.asked = Integer.parseInt(mAsked.group(1));

            java.util.regex.Matcher mAtt = java.util.regex.Pattern.compile("Attempted:\\s*(\\d+)").matcher(desc);
            if (mAtt.find()) tm.attempted = Integer.parseInt(mAtt.group(1));

            java.util.regex.Matcher mCorr = java.util.regex.Pattern.compile("Correct:\\s*(\\d+)").matcher(desc);
            if (mCorr.find()) tm.correct = Integer.parseInt(mCorr.group(1));

            java.util.regex.Matcher mMarks = java.util.regex.Pattern.compile("Marks:\\s*(-?\\d+(?:\\.\\d+)?)/(\\d+(?:\\.\\d+)?)").matcher(desc);
            if (mMarks.find()) {
                tm.obtainedMarks = Double.parseDouble(mMarks.group(1));
                tm.totalMarks = Double.parseDouble(mMarks.group(2));
                tm.hasMarks = true;
            }

            java.util.regex.Matcher mNeg = java.util.regex.Pattern.compile("Neg:\\s*(\\d+(?:\\.\\d+)?)").matcher(desc);
            if (mNeg.find()) {
                tm.negativeMarks = Double.parseDouble(mNeg.group(1));
                tm.hasMarks = true;
            }
        } catch (Exception ignored) {}
        return tm;
    }

    private static String formatMarkValue(double val) {
        if (Math.abs(val - Math.rint(val)) < 1e-6) {
            return String.valueOf((long) Math.rint(val));
        }
        return String.format(java.util.Locale.US, "%.2f", val).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static int[] parseTestMetrics(String desc) {
        TestMetrics tm = parseTestMetricsFull(desc);
        return new int[]{tm.asked, tm.correct};
    }

    private static String[] parseTestTypeAndName(String desc) {
        if (desc == null || !desc.startsWith("Test: ")) {
            return new String[]{"Test", "-"};
        }
        String content = desc.substring("Test: ".length());
        int metaIdx = content.indexOf(" (Asked:");
        if (metaIdx != -1) {
            content = content.substring(0, metaIdx);
        }
        int commaIdx = content.indexOf(",");
        if (commaIdx != -1) {
            String tType = content.substring(0, commaIdx).trim();
            String tName = content.substring(commaIdx + 1).trim();
            return new String[]{tType.isEmpty() ? "Test" : tType, tName.isEmpty() ? "-" : tName};
        }
        String tType = content.trim();
        return new String[]{tType.isEmpty() ? "Test" : tType, "-"};
    }

    private List<SessionRecord> getSessionsForAnalysis() {
        List<SessionRecord> allSessions = new ArrayList<>(storageService.loadSessions());

        // 1. Synthesize ongoing Stopwatch session if active
        if (stopwatchStarted && stopwatchSessionStart != null && stopwatchSubject != null && !stopwatchSubject.isBlank()) {
            long currentElapsedMillis = stopwatchElapsedMillis;
            if (stopwatchRunning) {
                currentElapsedMillis += (System.nanoTime() - stopwatchStartNano) / 1_000_000;
            }
            long durationSec = Math.max(1, currentElapsedMillis / 1000);
            String activityDetail = getCurrentStopwatchActivityDetail();
            LocalDateTime now = LocalDateTime.now();

            if (resumedSession != null && resumedSession.getType() == SessionRecord.SessionType.STOPWATCH) {
                boolean replaced = false;
                for (int i = 0; i < allSessions.size(); i++) {
                    SessionRecord s = allSessions.get(i);
                    if (s.getStartTime().equals(resumedSession.getStartTime()) &&
                        s.getSubject().equalsIgnoreCase(resumedSession.getSubject()) &&
                        s.getType() == resumedSession.getType()) {
                        int totalPauses = resumedSession.getPauseCount() + currentSessionPauseCount;
                        allSessions.set(i, new SessionRecord(
                            SessionRecord.SessionType.STOPWATCH,
                            stopwatchSubject,
                            stopwatchSessionStart,
                            now,
                            durationSec,
                            activityDetail.isEmpty() ? resumedSession.getDescription() : activityDetail,
                            totalPauses,
                            resumedSession.getQuestionsSolved()
                        ));
                        replaced = true;
                        break;
                    }
                }
                if (!replaced) {
                    allSessions.add(new SessionRecord(
                        SessionRecord.SessionType.STOPWATCH,
                        stopwatchSubject,
                        stopwatchSessionStart,
                        now,
                        durationSec,
                        activityDetail,
                        currentSessionPauseCount,
                        0
                    ));
                }
            } else if (durationSec > 0) {
                allSessions.add(new SessionRecord(
                    SessionRecord.SessionType.STOPWATCH,
                    stopwatchSubject,
                    stopwatchSessionStart,
                    now,
                    durationSec,
                    activityDetail,
                    currentSessionPauseCount,
                    0
                ));
            }
        }

        // 2. Synthesize ongoing Timer session if active
        if (timerStarted && timerSessionStart != null) {
            String subject = (String) timerSubjectCombo.getSelectedItem();
            if (subject == null || subject.isBlank()) subject = "General";
            long elapsedSec = Math.max(1, timerTotalSeconds - timerRemainingSeconds);
            LocalDateTime now = LocalDateTime.now();

            if (resumedSession != null && resumedSession.getType() == SessionRecord.SessionType.TIMER) {
                boolean replaced = false;
                for (int i = 0; i < allSessions.size(); i++) {
                    SessionRecord s = allSessions.get(i);
                    if (s.getStartTime().equals(resumedSession.getStartTime()) &&
                        s.getSubject().equalsIgnoreCase(resumedSession.getSubject()) &&
                        s.getType() == resumedSession.getType()) {
                        long newDuration = resumedSession.getDurationSeconds() + elapsedSec;
                        int totalPauses = resumedSession.getPauseCount() + currentSessionPauseCount;
                        allSessions.set(i, new SessionRecord(
                            SessionRecord.SessionType.TIMER,
                            subject,
                            timerSessionStart,
                            now,
                            newDuration,
                            resumedSession.getDescription(),
                            totalPauses
                        ));
                        replaced = true;
                        break;
                    }
                }
                if (!replaced) {
                    allSessions.add(new SessionRecord(
                        SessionRecord.SessionType.TIMER,
                        subject,
                        timerSessionStart,
                        now,
                        elapsedSec,
                        resumedSession.getDescription(),
                        currentSessionPauseCount
                    ));
                }
            } else if (elapsedSec > 0) {
                allSessions.add(new SessionRecord(
                    SessionRecord.SessionType.TIMER,
                    subject,
                    timerSessionStart,
                    now,
                    elapsedSec,
                    "Timer Session",
                    currentSessionPauseCount
                ));
            }
        }

        return allSessions;
    }

    private void refreshAnalysis() {
        List<SessionRecord> rawSessions = getSessionsForAnalysis();
        
        // Filter based on selected time period
        String period = (String) analysisPeriodCombo.getSelectedItem();
        if (period == null) period = "All Time";
        
        java.time.format.DateTimeFormatter customLabelFormatter = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);

        if ("Custom Range...".equals(period)) {
            DateRange dr = promptDateRange("Select Analysis Date Range", LocalDate.now().minusDays(7), LocalDate.now());
            if (dr != null) {
                customAnalysisStartDate = dr.startDate;
                customAnalysisEndDate = dr.endDate;
                String customLabel = "Custom: " + dr.startDate.format(customLabelFormatter) + " to " + dr.endDate.format(customLabelFormatter);
                
                // Temporarily disable action listener of combobox to avoid infinite loops
                java.awt.event.ActionListener[] listeners = analysisPeriodCombo.getActionListeners();
                for (java.awt.event.ActionListener l : listeners) {
                    analysisPeriodCombo.removeActionListener(l);
                }
                
                // Remove existing custom items starting with "Custom: "
                for (int i = 0; i < analysisPeriodCombo.getItemCount(); i++) {
                    String item = analysisPeriodCombo.getItemAt(i);
                    if (item != null && item.startsWith("Custom: ")) {
                        analysisPeriodCombo.removeItemAt(i);
                        break;
                    }
                }
                
                // Insert new custom item before "Custom Range..."
                int insertIndex = analysisPeriodCombo.getItemCount() - 1; // before "Custom Range..."
                analysisPeriodCombo.insertItemAt(customLabel, insertIndex);
                analysisPeriodCombo.setSelectedItem(customLabel);
                previousAnalysisPeriod = customLabel;
                
                // Re-enable action listeners
                for (java.awt.event.ActionListener l : listeners) {
                    analysisPeriodCombo.addActionListener(l);
                }
                
                period = customLabel;
            } else {
                // User cancelled, revert to previous selection
                java.awt.event.ActionListener[] listeners = analysisPeriodCombo.getActionListeners();
                for (java.awt.event.ActionListener l : listeners) {
                    analysisPeriodCombo.removeActionListener(l);
                }
                analysisPeriodCombo.setSelectedItem(previousAnalysisPeriod);
                for (java.awt.event.ActionListener l : listeners) {
                    analysisPeriodCombo.addActionListener(l);
                }
                return;
            }
        } else if (!period.startsWith("Custom: ")) {
            previousAnalysisPeriod = period;
            customAnalysisStartDate = null;
            customAnalysisEndDate = null;
        } else {
            // It is the custom label, e.g., "Custom: 2026-06-01 to 2026-06-10"
            // Extract dates
            try {
                String datesPart = period.substring("Custom: ".length());
                String[] parts = datesPart.split(" to ");
                customAnalysisStartDate = LocalDate.parse(parts[0], customLabelFormatter);
                customAnalysisEndDate = LocalDate.parse(parts[1], customLabelFormatter);
            } catch (Exception e) {
                customAnalysisStartDate = null;
                customAnalysisEndDate = null;
            }
        }
        
        final String finalPeriod = period;
        LocalDate today = studyDayService.getCurrentStudyDate();
        StudyDayRange activeRange = resolveAnalysisRange(finalPeriod);
        boolean isSingleDay = !activeRange.isAllTime()
            && activeRange.getStartStudyDate() != null
            && activeRange.getStartStudyDate().equals(activeRange.getEndStudyDate());
        LocalDate singleDayTargetDate = isSingleDay ? activeRange.getStartStudyDate() : today;
        LocalDate endDate = (!activeRange.isAllTime() && activeRange.getEndStudyDate() != null)
            ? activeRange.getEndStudyDate() : today;

        List<SessionAllocation> allocations = studyDayService.allocateSessions(rawSessions, activeRange);
        List<SessionRecord> sessions = allocations.stream()
            .map(SessionAllocation::getOriginalSession)
            .distinct()
            .collect(Collectors.toList());

        int totalSessions = (int) allocations.stream().filter(SessionAllocation::isAttributesDiscreteMetrics).count();
        long totalSeconds = allocations.stream().mapToLong(SessionAllocation::getAllocatedActiveSeconds).sum();
        
        totalDurationValueLabel.setText(formatDuration(totalSeconds));

        // Total Sessions card calculations (filtered by sessionsFilterCombo)
        String sessionTypeFilter = "All";
        if (sessionsFilterCombo != null) {
            sessionTypeFilter = (String) sessionsFilterCombo.getSelectedItem();
            if (sessionTypeFilter == null) sessionTypeFilter = "All";
        }
        
        final String finalTypeFilter = sessionTypeFilter;
        List<SessionAllocation> cardAllocations = allocations.stream()
            .filter(alloc -> {
                String desc = alloc.getOriginalSession().getDescription() != null
                    ? alloc.getOriginalSession().getDescription() : "";
                if ("All".equals(finalTypeFilter)) return true;
                if ("Questions".equals(finalTypeFilter)) return desc.startsWith("Questions: ");
                if ("Revision".equals(finalTypeFilter)) return desc.startsWith("Revision: ");
                if ("Lecture".equals(finalTypeFilter)) return desc.startsWith("Lecture: ");
                if ("Test".equals(finalTypeFilter)) return desc.startsWith("Test: ");
                if ("General".equals(finalTypeFilter)) {
                    return !desc.startsWith("Questions: ") && !desc.startsWith("Revision: ")
                        && !desc.startsWith("Lecture: ") && !desc.startsWith("Test: ");
                }
                return true;
            })
            .collect(Collectors.toList());

        int totalCardSessions = (int) cardAllocations.stream().filter(SessionAllocation::isAttributesDiscreteMetrics).count();
        if (totalCardSessions == 0 && !cardAllocations.isEmpty()) {
            totalCardSessions = (int) cardAllocations.stream().map(SessionAllocation::getOriginalSession).distinct().count();
        }
        long totalCardSeconds = cardAllocations.stream().mapToLong(SessionAllocation::getAllocatedActiveSeconds).sum();
        long totalCardSpanSeconds = 0;
        for (SessionAllocation alloc : cardAllocations) {
            long span = java.time.Duration.between(alloc.getIntervalStart(), alloc.getIntervalEnd()).toSeconds();
            totalCardSpanSeconds += Math.max(0L, span);
        }
        double cardEfficiency = totalCardSpanSeconds > 0 ? ((double) totalCardSeconds / totalCardSpanSeconds) * 100.0 : 100.0;

        totalSessionsValueLabel.setText(String.valueOf(totalCardSessions));
        if (totalCardSessions > 0) {
            avgSessionLabel.setText("Avg Duration: " + formatDuration(totalCardSeconds / totalCardSessions));
            studyEfficiencyLabel.setText(String.format("Study Efficiency: %.1f%%", cardEfficiency));
        } else {
            avgSessionLabel.setText("Avg Duration: 00:00:00");
            studyEfficiencyLabel.setText("Study Efficiency: 100.0%");
        }

        // Active day average (overall)
        long uniqueDays = allocations.stream()
            .filter(a -> a.getAllocatedActiveSeconds() > 0)
            .map(SessionAllocation::getStudyDate)
            .distinct()
            .count();
        if (uniqueDays > 0) {
            activeDayAvgLabel.setText("Active Day Avg: " + formatDuration(totalSeconds / uniqueDays));
        } else {
            activeDayAvgLabel.setText("Active Day Avg: 00:00:00");
        }

        // Mid-session breaks (overall)
        long totalSpanSeconds = 0;
        long totalActiveSeconds = 0;
        for (SessionAllocation alloc : allocations) {
            long span = java.time.Duration.between(alloc.getIntervalStart(), alloc.getIntervalEnd()).toSeconds();
            totalSpanSeconds += Math.max(0L, span);
            totalActiveSeconds += alloc.getAllocatedActiveSeconds();
        }
        long totalMidSessionBreaks = Math.max(0, totalSpanSeconds - totalActiveSeconds);

        if (totalSessions > 0 || !allocations.isEmpty()) {
            midSessionBreakLabel.setText(String.format("Mid-Session Breaks: %s", formatDuration(totalMidSessionBreaks)));
        } else {
            midSessionBreakLabel.setText("Mid-Session Breaks: 00:00:00");
        }

        // XP Calculation
        int totalXpGained = 0;
        int totalXpDeducted = 0;
        
        java.util.Map<LocalDate, Integer> dailyNetXp = new java.util.HashMap<>();
        java.util.Map<LocalDate, Integer> dailyGainedXp = new java.util.HashMap<>();
        java.util.Map<LocalDate, Integer> dailyDeductedXp = new java.util.HashMap<>();
        java.util.Map<LocalDate, Long> dailyActiveSec = new java.util.HashMap<>();
        java.util.Map<LocalDate, Long> dailyBreakSec = new java.util.HashMap<>();

        for (SessionAllocation alloc : allocations) {
            LocalDate date = alloc.getStudyDate();
            long active = alloc.getAllocatedActiveSeconds();
            long span = java.time.Duration.between(alloc.getIntervalStart(), alloc.getIntervalEnd()).toSeconds();
            long breakS = Math.max(0, span - active);

            dailyActiveSec.put(date, dailyActiveSec.getOrDefault(date, 0L) + active);
            dailyBreakSec.put(date, dailyBreakSec.getOrDefault(date, 0L) + breakS);
        }

        for (LocalDate date : dailyActiveSec.keySet()) {
            long activeSec = dailyActiveSec.get(date);
            long breakSec = dailyBreakSec.get(date);

            int gained = (int) Math.round(activeSec / 60.0);
            int deducted = (int) Math.round(breakSec / 60.0 * 0.25);
            int net = gained - deducted;

            dailyGainedXp.put(date, gained);
            dailyDeductedXp.put(date, deducted);
            dailyNetXp.put(date, net);

            totalXpGained += gained;
            totalXpDeducted += deducted;
        }

        int totalNetXp = totalXpGained - totalXpDeducted;
        xpValueLabel.setText(String.format("%s%d XP", totalNetXp >= 0 ? "+" : "", totalNetXp));
        xpBreakdownLabel.setText(String.format("Gained: +%d | Breaks: -%d", totalXpGained, totalXpDeducted));

        // Calculate peak and average
        int peakXp = 0;
        LocalDate peakDate = null;
        for (java.util.Map.Entry<LocalDate, Integer> entry : dailyNetXp.entrySet()) {
            if (peakDate == null || entry.getValue() > peakXp) {
                peakXp = entry.getValue();
                peakDate = entry.getKey();
            }
        }

        long activeDaysCount = dailyNetXp.size();
        double avgXpPerDay = activeDaysCount > 0 ? (double) totalNetXp / activeDaysCount : 0.0;

        java.time.format.DateTimeFormatter xpJdFormatter = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);

        if (peakDate != null) {
            xpAnalyticsLabel.setText(String.format("Avg: %.1f/day | Peak: %d (%s)", avgXpPerDay, peakXp, peakDate.format(xpJdFormatter)));
        } else {
            xpAnalyticsLabel.setText(String.format("Avg: %.1f/day | Peak: -", avgXpPerDay));
        }

        // Populate Daily XP table
        dailyXpAnalysisModel.setRowCount(0);
        dailyNetXp.keySet().stream()
            .sorted(java.util.Comparator.reverseOrder())
            .forEach(date -> {
                long active = dailyActiveSec.get(date);
                long breakS = dailyBreakSec.get(date);
                int gained = dailyGainedXp.get(date);
                int deducted = dailyDeductedXp.get(date);
                int net = dailyNetXp.get(date);

                String dayOfWeekName = date.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault());
                String dateStr = date.format(xpJdFormatter) + " (" + dayOfWeekName + ")";

                dailyXpAnalysisModel.addRow(new Object[]{
                    dateStr,
                    formatDuration(active),
                    formatDuration(breakS),
                    String.format("+%d", gained),
                    String.format("-%d", deducted),
                    String.format("%s%d", net >= 0 ? "+" : "", net)
                });
            });

        // Goal & Streak update


        int dailyGoalMinutes = storageService.loadDailyGoalMinutes();

        if (isSingleDay) {
            GoalStreakStats stats = calculateGoalStreakStats(singleDayTargetDate);
            String labelPrefix = "Today";
            if (finalPeriod.equals("Yesterday")) {
                labelPrefix = "Yesterday";
            } else if (finalPeriod.startsWith("Custom: ")) {
                labelPrefix = singleDayTargetDate.format(xpJdFormatter);
            }

            goalProgressLabel.setText(String.format("%s: %d / %d mins (%d%%)", 
                labelPrefix, stats.todayMinutes, stats.dailyGoalMinutes, 
                stats.dailyGoalMinutes > 0 ? (stats.todayMinutes * 100 / stats.dailyGoalMinutes) : 0));
            
            int percent = stats.dailyGoalMinutes > 0 ? Math.min(100, stats.todayMinutes * 100 / stats.dailyGoalMinutes) : 0;
            goalProgressBar.setValue(percent);
            if (stats.todayGoalMet) {
                goalProgressBar.setForeground(new java.awt.Color(46, 139, 87));
            } else {
                goalProgressBar.setForeground(new java.awt.Color(70, 130, 180));
            }
            
            streakLabel.setText(String.format("Streak: %d days %s (Max: %d 🏆)", 
                stats.currentStreak, stats.currentStreak > 0 ? "🔥" : "💤", stats.maxStreak));
        } else {
            long daysInPeriod = 1;
            switch (finalPeriod) {
                case "This Week":
                    LocalDate startOfWeek = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
                    daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(startOfWeek, today) + 1;
                    break;
                case "Last 7 Days":
                    daysInPeriod = 7;
                    break;
                case "This Month":
                    LocalDate startOfMonth = today.withDayOfMonth(1);
                    daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(startOfMonth, today) + 1;
                    break;
                case "Last 30 Days":
                    daysInPeriod = 30;
                    break;
                default:
                    if (finalPeriod.startsWith("Custom: ") && customAnalysisStartDate != null && customAnalysisEndDate != null) {
                        daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(customAnalysisStartDate, customAnalysisEndDate) + 1;
                    } else {
                        // All Time
                        if (allocations.isEmpty()) {
                            daysInPeriod = 1;
                        } else {
                            LocalDate earliest = allocations.stream()
                                .map(SessionAllocation::getStudyDate)
                                .min(LocalDate::compareTo)
                                .orElse(today);
                            daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(earliest, today) + 1;
                        }
                    }
                    break;
            }
            if (daysInPeriod <= 0) {
                daysInPeriod = 1;
            }

            double avgMinutes = (double) totalSeconds / (daysInPeriod * 60.0);
            int percent = dailyGoalMinutes > 0 ? (int) Math.round((avgMinutes * 100.0) / dailyGoalMinutes) : 0;

            goalProgressLabel.setText(String.format("Average: %.1f / %d mins (%d%%)", 
                avgMinutes, dailyGoalMinutes, percent));

            goalProgressBar.setValue(Math.min(100, percent));
            if (avgMinutes >= dailyGoalMinutes) {
                goalProgressBar.setForeground(new java.awt.Color(46, 139, 87));
            } else {
                goalProgressBar.setForeground(new java.awt.Color(70, 130, 180));
            }

            GoalStreakStats stats = calculateGoalStreakStats(endDate);
            streakLabel.setText(String.format("Streak: %d days %s (Max: %d 🏆)", 
                stats.currentStreak, stats.currentStreak > 0 ? "🔥" : "💤", stats.maxStreak));
        }
        
        // Subject breakdown
        subjectAnalysisModel.setRowCount(0);
        java.util.Map<String, Long> bySubjectAllTime = rawSessions.stream()
            .collect(Collectors.groupingBy(SessionRecord::getSubject, Collectors.summingLong(SessionRecord::getDurationSeconds)));
        
        bySubjectAllTime.entrySet().stream()
            .sorted(java.util.Map.Entry.comparingByKey())
            .forEach(entry -> {
                subjectAnalysisModel.addRow(new Object[]{
                    entry.getKey(),
                    formatDuration(entry.getValue())
                });
            });

        // Subject distribution chart and most active subject metrics (Filtered)
        java.util.Map<String, Long> bySubjectFiltered = new java.util.LinkedHashMap<>();
        for (SessionAllocation alloc : allocations) {
            bySubjectFiltered.merge(alloc.getOriginalSession().getSubject(), alloc.getAllocatedActiveSeconds(), Long::sum);
        }
        subjectPieChart.setData(bySubjectFiltered);

        // Activity distribution chart (Filtered)
        java.util.Map<String, Long> byActivityFiltered = new java.util.LinkedHashMap<>();
        for (SessionAllocation alloc : allocations) {
            SessionRecord s = alloc.getOriginalSession();
            String d = s.getDescription() != null ? s.getDescription() : "";
            String cat;
            if (d.startsWith("Questions: ")) {
                String qContent = d.substring("Questions: ".length());
                if (qContent.startsWith("DPP Questions")) cat = "DPP Questions";
                else if (qContent.startsWith("Practice Book Questions")) cat = "Practice Book";
                else if (qContent.startsWith("Previous Year Questions")) cat = "Previous Year";
                else cat = "Questions";
            } else if (d.startsWith("Lecture: ")) {
                cat = "Lecture";
            } else if (d.startsWith("Revision: ")) {
                cat = "Revision";
            } else if (d.startsWith("Test: ")) {
                cat = "Test";
            } else {
                cat = "General / Other";
            }
            byActivityFiltered.put(cat, byActivityFiltered.getOrDefault(cat, 0L) + alloc.getAllocatedActiveSeconds());
        }
        activityPieChart.setData(byActivityFiltered);

        String mostActive = bySubjectFiltered.entrySet().stream()
            .max(java.util.Map.Entry.comparingByValue())
            .map(entry -> entry.getKey() + " (" + formatDuration(entry.getValue()) + ")")
            .orElse("None");
        
        if (mostActive.length() > 25) {
            mostActive = mostActive.substring(0, 22) + "...";
        }
        mostActiveSubjectLabel.setText("Most Active: " + mostActive);

        // Chapter breakdown
        chapterAnalysisModel.setRowCount(0);
        java.util.Map<String, Long> byChapter = new java.util.TreeMap<>();
        for (SessionRecord session : rawSessions) {
            String desc = session.getDescription();
            if (desc.startsWith("Lecture: ")) {
                String chName = "Unknown Chapter";
                int chStart = desc.indexOf("Ch ");
                if (chStart != -1) {
                    int commaIndex = desc.indexOf(",", chStart);
                    if (commaIndex != -1) {
                        chName = desc.substring(chStart, commaIndex).trim();
                    } else {
                        chName = desc.substring(chStart).trim();
                    }
                }
                String key = session.getSubject() + " - " + chName;
                byChapter.put(key, byChapter.getOrDefault(key, 0L) + session.getDurationSeconds());
            }
        }
        for (java.util.Map.Entry<String, Long> entry : byChapter.entrySet()) {
            chapterAnalysisModel.addRow(new Object[]{
                entry.getKey(),
                formatDuration(entry.getValue())
            });
        }

        // Activity breakdown
        long dppSec = 0;
        long practiceSec = 0;
        long pyqSec = 0;
        long revisionSec = 0;
        long testSec = 0;
        long generalSec = 0;
        int dppQ = 0;
        int practiceQ = 0;
        int pyqQ = 0;
        int testAskedTotal = 0;
        java.util.Map<String, Long> byRevisionTopic = new java.util.HashMap<>();
        java.util.Map<String, Long> byQuestionTopicDuration = new java.util.HashMap<>();
        java.util.Map<String, Integer> byQuestionTopicSolved = new java.util.HashMap<>();
 
        String topicFilter = "All (Practice & PYQ)";
        if (questionsTopicFilterCombo != null) {
            topicFilter = (String) questionsTopicFilterCombo.getSelectedItem();
            if (topicFilter == null) topicFilter = "All (Practice & PYQ)";
        }
        
        String questionsSubjectFilter = "All Subjects";
        if (questionsSubjectFilterCombo != null) {
            questionsSubjectFilter = (String) questionsSubjectFilterCombo.getSelectedItem();
            if (questionsSubjectFilter == null) questionsSubjectFilter = "All Subjects";
        }
        
        String activitySubjectFilter = "All Subjects";
        if (activitySubjectFilterCombo != null) {
            activitySubjectFilter = (String) activitySubjectFilterCombo.getSelectedItem();
            if (activitySubjectFilter == null) activitySubjectFilter = "All Subjects";
        }

        String revisionSubjectFilter = "All Subjects";
        if (revisionSubjectFilterCombo != null) {
            revisionSubjectFilter = (String) revisionSubjectFilterCombo.getSelectedItem();
            if (revisionSubjectFilter == null) revisionSubjectFilter = "All Subjects";
        }

        for (SessionAllocation alloc : allocations) {
            SessionRecord session = alloc.getOriginalSession();
            String desc = session.getDescription() != null ? session.getDescription() : "";
            long sec = alloc.getAllocatedActiveSeconds();
            int attributedQ = alloc.getAttributedQuestionsSolved();
            boolean countDiscrete = alloc.isAttributesDiscreteMetrics();
            boolean matchesActivitySubject = "All Subjects".equals(activitySubjectFilter) || session.getSubject().equalsIgnoreCase(activitySubjectFilter);
            boolean matchesRevisionSubject = "All Subjects".equals(revisionSubjectFilter) || session.getSubject().equalsIgnoreCase(revisionSubjectFilter);

            if (desc.startsWith("Questions: ")) {
                String qType = desc.substring("Questions: ".length());
                if (matchesActivitySubject) {
                    if (qType.startsWith("DPP Questions")) {
                        dppSec += sec;
                        dppQ += attributedQ;
                    } else if (qType.startsWith("Practice Book Questions")) {
                        practiceSec += sec;
                        practiceQ += attributedQ;
                    } else if (qType.startsWith("Previous Year Questions")) {
                        pyqSec += sec;
                        pyqQ += attributedQ;
                    } else {
                        generalSec += sec;
                    }
                }

                boolean includeTopic = false;
                if ("All (Practice & PYQ)".equals(topicFilter)) {
                    includeTopic = qType.startsWith("Practice Book Questions") || qType.startsWith("Previous Year Questions");
                } else if ("Practice Book".equals(topicFilter)) {
                    includeTopic = qType.startsWith("Practice Book Questions");
                } else if ("Previous Year".equals(topicFilter)) {
                    includeTopic = qType.startsWith("Previous Year Questions");
                }

                if (includeTopic) {
                    boolean subjectMatches = "All Subjects".equals(questionsSubjectFilter) || session.getSubject().equalsIgnoreCase(questionsSubjectFilter);
                    if (subjectMatches) {
                        // Parse the topic (qDesc) from the description
                        String content = desc.substring("Questions: ".length());
                        int solvedIdx = content.indexOf(" (Solved:");
                        if (solvedIdx != -1) {
                            content = content.substring(0, solvedIdx);
                        }
                        String qDesc = "";
                        int commaIdx = content.indexOf(',');
                        if (commaIdx != -1) {
                            qDesc = content.substring(commaIdx + 1).trim();
                        }
                        if (qDesc.isEmpty()) {
                            qDesc = "General / Unnamed";
                        }
                        byQuestionTopicDuration.put(qDesc, byQuestionTopicDuration.getOrDefault(qDesc, 0L) + sec);
                        byQuestionTopicSolved.put(qDesc, byQuestionTopicSolved.getOrDefault(qDesc, 0) + attributedQ);
                    }
                }
            } else if (desc.startsWith("Revision: ")) {
                if (matchesActivitySubject) {
                    revisionSec += sec;
                }
                if (matchesRevisionSubject) {
                    String topic = desc.substring("Revision: ".length()).trim();
                    if (topic.isEmpty()) topic = "General/Unnamed";
                    byRevisionTopic.put(topic, byRevisionTopic.getOrDefault(topic, 0L) + sec);
                }
            } else if (desc.startsWith("Test: ")) {
                if (matchesActivitySubject) {
                    testSec += sec;
                    if (countDiscrete) {
                        int[] tm = parseTestMetrics(desc);
                        testAskedTotal += tm[0];
                    }
                }
            } else if (!desc.startsWith("Lecture: ")) {
                if (matchesActivitySubject) {
                    generalSec += sec;
                }
            }
        }
 
        String dppAvg = "-";
        if (dppQ > 0) {
            dppAvg = formatAvgQTime((double) dppSec / dppQ);
        }
        String practiceAvg = "-";
        if (practiceQ > 0) {
            practiceAvg = formatAvgQTime((double) practiceSec / practiceQ);
        }
        String pyqAvg = "-";
        if (pyqQ > 0) {
            pyqAvg = formatAvgQTime((double) pyqSec / pyqQ);
        }
        String testAvg = "-";
        if (testAskedTotal > 0) {
            testAvg = formatAvgQTime((double) testSec / testAskedTotal);
        }

        activityAnalysisModel.setRowCount(0);
        activityAnalysisModel.addRow(new Object[]{"DPP Questions", formatDuration(dppSec), dppQ > 0 ? String.valueOf(dppQ) : "-", dppAvg});
        activityAnalysisModel.addRow(new Object[]{"Practice Book Questions", formatDuration(practiceSec), practiceQ > 0 ? String.valueOf(practiceQ) : "-", practiceAvg});
        activityAnalysisModel.addRow(new Object[]{"Previous Year Questions", formatDuration(pyqSec), pyqQ > 0 ? String.valueOf(pyqQ) : "-", pyqAvg});
        activityAnalysisModel.addRow(new Object[]{"Revision (Total)", formatDuration(revisionSec), "-", "-"});
        activityAnalysisModel.addRow(new Object[]{"Test Series", formatDuration(testSec), testAskedTotal > 0 ? String.valueOf(testAskedTotal) : "-", testAvg});
        activityAnalysisModel.addRow(new Object[]{"General / Other", formatDuration(generalSec), "-", "-"});
 
        revisionAnalysisModel.setRowCount(0);
        java.util.List<java.util.Map.Entry<String, Long>> sortedRevisions = new java.util.ArrayList<>(byRevisionTopic.entrySet());
        sortedRevisions.sort((e1, e2) -> Long.compare(e2.getValue(), e1.getValue()));
        for (java.util.Map.Entry<String, Long> entry : sortedRevisions) {
            revisionAnalysisModel.addRow(new Object[]{entry.getKey(), formatDuration(entry.getValue())});
        }

        questionsByTopicAnalysisModel.setRowCount(0);
        java.util.List<java.util.Map.Entry<String, Long>> sortedQuestionTopics = new java.util.ArrayList<>(byQuestionTopicDuration.entrySet());
        sortedQuestionTopics.sort((e1, e2) -> Long.compare(e2.getValue(), e1.getValue()));
        for (java.util.Map.Entry<String, Long> entry : sortedQuestionTopics) {
            String topic = entry.getKey();
            long sec = entry.getValue();
            int solved = byQuestionTopicSolved.getOrDefault(topic, 0);
            String avgTimeStr = "-";
            if (solved > 0) {
                avgTimeStr = formatAvgQTime((double) sec / solved);
            }
            questionsByTopicAnalysisModel.addRow(new Object[]{
                topic,
                formatDuration(sec),
                solved > 0 ? String.valueOf(solved) : "-",
                avgTimeStr
            });
        }

        // Test Series Performance table + summary (filtered by period, Subject, Test Type, and Topic)
        String testSubFilter = "All Subjects";
        if (testSubjectFilterCombo != null && testSubjectFilterCombo.getSelectedItem() != null) {
            testSubFilter = (String) testSubjectFilterCombo.getSelectedItem();
        }
        String testTypFilter = "All Tests";
        if (testTypeFilterCombo != null && testTypeFilterCombo.getSelectedItem() != null) {
            testTypFilter = (String) testTypeFilterCombo.getSelectedItem();
        }
        String testTopFilter = "All Topics";
        if (testTopicFilterCombo != null) {
            if (testTopicFilterCombo.getSelectedItem() != null) {
                testTopFilter = (String) testTopicFilterCombo.getSelectedItem();
            }
            java.util.Set<String> allTopics = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (SessionRecord s : rawSessions) {
                String d = s.getDescription() != null ? s.getDescription() : "";
                if (d.startsWith("Test: ")) {
                    String[] parsed = parseTestTypeAndName(d);
                    if (!"-".equals(parsed[1])) {
                        for (String tok : parsed[1].split("[,;]")) {
                            String trimmedTok = tok.trim();
                            if (!trimmedTok.isEmpty()) {
                                allTopics.add(trimmedTok);
                            }
                        }
                    }
                }
            }
            java.awt.event.ActionListener[] tListeners = testTopicFilterCombo.getActionListeners();
            for (java.awt.event.ActionListener l : tListeners) testTopicFilterCombo.removeActionListener(l);
            DefaultComboBoxModel<String> tModel = new DefaultComboBoxModel<>();
            tModel.addElement("All Topics");
            for (String t : allTopics) tModel.addElement(t);
            testTopicFilterCombo.setModel(tModel);
            if (allTopics.contains(testTopFilter)) {
                testTopicFilterCombo.setSelectedItem(testTopFilter);
            } else {
                testTopFilter = "All Topics";
                testTopicFilterCombo.setSelectedIndex(0);
            }
            for (java.awt.event.ActionListener l : tListeners) testTopicFilterCombo.addActionListener(l);
        }

        final String finalTestSub = testSubFilter;
        final String finalTestTyp = testTypFilter;
        final String finalTestTop = testTopFilter;

        displayedTestSessions = allocations.stream()
            .filter(SessionAllocation::isAttributesDiscreteMetrics)
            .map(SessionAllocation::getOriginalSession)
            .filter(s -> {
                String d = s.getDescription() != null ? s.getDescription() : "";
                if (!d.startsWith("Test: ")) return false;
                if (!"All Subjects".equals(finalTestSub) && !s.getSubject().equalsIgnoreCase(finalTestSub)) return false;
                String[] parsed = parseTestTypeAndName(d);
                if (!"All Tests".equals(finalTestTyp) && !parsed[0].equalsIgnoreCase(finalTestTyp)) return false;
                if (!"All Topics".equals(finalTestTop)) {
                    boolean matchedTopic = false;
                    if (!"-".equals(parsed[1])) {
                        for (String tok : parsed[1].split("[,;]")) {
                            if (tok.trim().equalsIgnoreCase(finalTestTop)) {
                                matchedTopic = true;
                                break;
                            }
                        }
                    }
                    if (!matchedTopic) return false;
                }
                return true;
            })
            .sorted((a, b) -> b.getStartTime().compareTo(a.getStartTime()))
            .collect(Collectors.toList());

        testAnalysisModel.setRowCount(0);
        int sumTestAsked = 0;
        int sumTestAttempted = 0;
        int sumTestCorrect = 0;
        int sumAccDenom = 0;
        int sumTimeDenom = 0;
        double sumObtMarks = 0.0;
        double sumTotMarks = 0.0;
        double sumNegMarks = 0.0;
        boolean anyHasMarks = false;
        long sumTestSec = 0;
        java.time.format.DateTimeFormatter testDateFmt = java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");

        for (SessionRecord ts : displayedTestSessions) {
            String d = ts.getDescription() != null ? ts.getDescription() : "";
            String[] parsed = parseTestTypeAndName(d);
            TestMetrics tm = parseTestMetricsFull(d);
            int tAsked = tm.asked;
            int tAttempted = tm.attempted;
            int tCorrect = tm.correct;
            long tSec = ts.getDurationSeconds();

            sumTestAsked += tAsked;
            sumTestAttempted += tAttempted;
            sumTestCorrect += tCorrect;
            int denom = tAttempted > 0 ? tAttempted : tAsked;
            sumAccDenom += denom;
            sumTimeDenom += (tAttempted > 0 ? tAttempted : tAsked);
            if (tm.hasMarks) {
                sumObtMarks += tm.obtainedMarks;
                sumTotMarks += tm.totalMarks;
                sumNegMarks += tm.negativeMarks;
                anyHasMarks = true;
            }
            sumTestSec += tSec;

            String accStr = denom > 0 ? String.format("%.1f%%", (tCorrect * 100.0) / denom) : "-";
            String avgTStr = denom > 0 ? formatAvgQTime((double) tSec / denom) : "-";
            String marksStr = tm.hasMarks
                ? (tm.totalMarks > 0 ? formatMarkValue(tm.obtainedMarks) + "/" + formatMarkValue(tm.totalMarks) : formatMarkValue(tm.obtainedMarks))
                : "-";
            String scorePctStr = (tm.hasMarks && tm.totalMarks > 0)
                ? String.format("%.1f%%", (tm.obtainedMarks * 100.0) / tm.totalMarks)
                : "-";
            String negStr = tm.hasMarks ? formatMarkValue(tm.negativeMarks) : "-";

            testAnalysisModel.addRow(new Object[]{
                ts.getStartTime().format(testDateFmt),
                ts.getSubject(),
                parsed[0],
                parsed[1],
                formatDuration(tSec),
                tAsked > 0 ? String.valueOf(tAsked) : "-",
                tAttempted > 0 ? String.valueOf(tAttempted) : "-",
                (tAsked > 0 || tAttempted > 0) ? String.valueOf(tCorrect) : "-",
                accStr,
                marksStr,
                scorePctStr,
                negStr,
                avgTStr
            });
        }

        String totalAccStr = sumAccDenom > 0 ? String.format("%.1f%%", (sumTestCorrect * 100.0) / sumAccDenom) : "-";
        String totalAvgTStr = sumTimeDenom > 0 ? formatAvgQTime((double) sumTestSec / sumTimeDenom) : "-";
        String totalMarksStr = anyHasMarks
            ? (sumTotMarks > 0
                ? String.format("%s/%s (%.1f%%)", formatMarkValue(sumObtMarks), formatMarkValue(sumTotMarks), (sumObtMarks * 100.0) / sumTotMarks)
                : formatMarkValue(sumObtMarks))
            : "-";
        String totalNegStr = anyHasMarks ? formatMarkValue(sumNegMarks) : "-";
        testSummaryLabel.setText(String.format(
            "Tests Taken: %d | Asked: %d | Attempted: %d | Correct: %d | Accuracy: %s | Marks: %s | Neg: %s | Avg Time/Q: %s",
            displayedTestSessions.size(), sumTestAsked, sumTestAttempted, sumTestCorrect, totalAccStr, totalMarksStr, totalNegStr, totalAvgTStr
        ));

        // Day of Week breakdown (Always Last 7 Days using logical study dates)
        StudyDayRange last7Range = studyDayService.resolvePeriod("Last 7 Days");
        List<SessionAllocation> last7Allocations = studyDayService.allocateSessions(rawSessions, last7Range);
        java.util.Map<java.time.DayOfWeek, Long> byDay = new java.util.HashMap<>();
        for (SessionAllocation alloc : last7Allocations) {
            byDay.merge(alloc.getStudyDate().getDayOfWeek(), alloc.getAllocatedActiveSeconds(), Long::sum);
        }
        weeklyBarChartPanel.setData(byDay);

        // Update session timeline (either single-day detailed timeline or multi-day average timeline)
        java.time.LocalTime effectiveBoundary = studyDayService.getEffectiveBoundary();
        if (isSingleDay) {
            dailyTimelinePanel.setSingleDayData(rawSessions, singleDayTargetDate, effectiveBoundary);
        } else {
            // Find days in period
            long daysInPeriod = 1;
            switch (finalPeriod) {
                case "This Week":
                    LocalDate startOfWeek = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
                    daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(startOfWeek, today) + 1;
                    break;
                case "Last 7 Days":
                    daysInPeriod = 7;
                    break;
                case "This Month":
                    LocalDate startOfMonth = today.withDayOfMonth(1);
                    daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(startOfMonth, today) + 1;
                    break;
                case "Last 30 Days":
                    daysInPeriod = 30;
                    break;
                default:
                    if (finalPeriod.startsWith("Custom: ") && customAnalysisStartDate != null && customAnalysisEndDate != null) {
                        daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(customAnalysisStartDate, customAnalysisEndDate) + 1;
                    } else {
                        // All Time
                        if (allocations.isEmpty()) {
                            daysInPeriod = 1;
                        } else {
                            LocalDate earliest = allocations.stream()
                                .map(SessionAllocation::getStudyDate)
                                .min(LocalDate::compareTo)
                                .orElse(today);
                            daysInPeriod = java.time.temporal.ChronoUnit.DAYS.between(earliest, today) + 1;
                        }
                    }
                    break;
            }
            if (daysInPeriod <= 0) {
                daysInPeriod = 1;
            }
            dailyTimelinePanel.setAverageData(allocations, daysInPeriod, effectiveBoundary);
        }

        if (timelineBorder != null) {
            if (isSingleDay) {
                String titleDateStr = "Today";
                if (finalPeriod.equals("Yesterday")) {
                    titleDateStr = "Yesterday";
                } else if (finalPeriod.startsWith("Custom: ")) {
                    titleDateStr = singleDayTargetDate.format(xpJdFormatter);
                }

                if (titleDateStr.equals("Today")) {
                    timelineBorder.setTitle("Today's Session Timeline");
                } else if (titleDateStr.equals("Yesterday")) {
                    timelineBorder.setTitle("Yesterday's Session Timeline");
                } else {
                    timelineBorder.setTitle("Session Timeline (" + titleDateStr + ")");
                }
            } else {
                String rangeLabel = finalPeriod;
                if (finalPeriod.startsWith("Custom: ")) {
                    rangeLabel = finalPeriod.substring("Custom: ".length());
                }
                timelineBorder.setTitle("Average Session Timeline (" + rangeLabel + ")");
            }
            if (dailyTimelinePanel.getParent() != null) {
                dailyTimelinePanel.getParent().repaint();
            }
        }

        // Heatmap update (always last 365 logical study days)
        LocalDate heatmapStart = today.minusDays(365);
        java.util.Map<LocalDate, Long> dailyDurations = studyDayService.aggregateByStudyDay(rawSessions);
        dailyDurations.entrySet().removeIf(e -> e.getKey().isBefore(heatmapStart));
        heatmapPanel.setData(dailyDurations, today);
    }

    private StudyDayRange resolveAnalysisRange(String period) {
        if (period != null && period.startsWith("Custom: ") && customAnalysisStartDate != null && customAnalysisEndDate != null) {
            return studyDayService.resolveDateRange("Custom", customAnalysisStartDate, customAnalysisEndDate);
        }
        return studyDayService.resolvePeriod(period, customAnalysisStartDate, customAnalysisEndDate);
    }

    private List<SessionRecord> getFilteredSessionsForPeriod(String period) {
        List<SessionRecord> rawSessions = getSessionsForAnalysis();
        StudyDayRange range = resolveAnalysisRange(period);
        return studyDayService.allocateSessions(rawSessions, range).stream()
            .map(SessionAllocation::getOriginalSession)
            .distinct()
            .collect(Collectors.toList());
    }

    private void showSessionsDialog(String title, List<SessionRecord> filteredSessions) {
        javax.swing.JDialog dialog = new javax.swing.JDialog(this, title, true);
        dialog.setSize(750, 450);
        dialog.setLocationRelativeTo(this);
        
        JPanel mainPanel = new JPanel(new BorderLayout(12, 12));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        
        JLabel headerLabel = new JLabel("Recorded Sessions: " + filteredSessions.size() + " found");
        headerLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        mainPanel.add(headerLabel, BorderLayout.NORTH);
        
        String[] columnNames = {"Start Time", "Subject", "Duration", "Description", "Pauses", "Questions"};
        DefaultTableModel model = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        for (SessionRecord s : filteredSessions) {
            model.addRow(new Object[]{
                s.getStartTime().format(formatter),
                s.getSubject(),
                formatDuration(s.getDurationSeconds()),
                s.getDescription() != null ? s.getDescription() : "",
                s.getPauseCount(),
                s.getQuestionsSolved() > 0 ? String.valueOf(s.getQuestionsSolved()) : "-"
            });
        }
        
        JTable table = new JTable(model);
        table.setRowHeight(24);
        
        ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
        table.setBackground(colors.cardBg);
        table.setForeground(colors.text);
        table.getTableHeader().setBackground(colors.buttonBg);
        table.getTableHeader().setForeground(colors.text);
        
        mainPanel.add(new JScrollPane(table), BorderLayout.CENTER);
        
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton closeButton = new JButton("Close");
        closeButton.addActionListener(e -> dialog.dispose());
        buttonPanel.add(closeButton);
        mainPanel.add(buttonPanel, BorderLayout.SOUTH);

        mainPanel.setBackground(colors.bg);
        headerLabel.setForeground(colors.text);
        buttonPanel.setBackground(colors.bg);
        closeButton.setBackground(colors.accent);
        closeButton.setForeground(java.awt.Color.WHITE);
        closeButton.setFocusPainted(false);
        
        dialog.setContentPane(mainPanel);
        dialog.setVisible(true);
    }

    private void addTableDoubleClickListener(JTable table, java.util.function.Consumer<Integer> onDoubleClicked) {
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = table.getSelectedRow();
                    if (row != -1) {
                        int modelRow = table.convertRowIndexToModel(row);
                        onDoubleClicked.accept(modelRow);
                    }
                }
            }
        });
    }

    private boolean isUpdatingLectureFields = false;

    private void applyStopwatchActivityDetail(String desc) {
        if (desc == null) desc = "";
        isUpdatingLectureFields = true;
        try {
        if (desc.startsWith("Questions: ")) {
            stopwatchActivityTypeCombo.setSelectedItem("Questions");
            String content = desc.substring("Questions: ".length());
            int commaIndex = content.indexOf(",");
            String qType;
            String qDesc = "";
            if (commaIndex != -1) {
                qType = content.substring(0, commaIndex).trim();
                qDesc = content.substring(commaIndex + 1).trim();
                int solvedIdx = qDesc.indexOf(" (Solved:");
                if (solvedIdx != -1) {
                    qDesc = qDesc.substring(0, solvedIdx).trim();
                }
            } else {
                qType = content.trim();
            }
            stopwatchQuestionTypeCombo.setSelectedItem(qType);
            selectOrAddQuestionDesc(qDesc);
        } else if (desc.startsWith("Lecture: ")) {
            stopwatchActivityTypeCombo.setSelectedItem("Lecture");
            String content = desc.substring("Lecture: ".length());
            int commaIndex = content.indexOf(",");
            String ch = "";
            String lec = "";
            if (commaIndex != -1) {
                String chPart = content.substring(0, commaIndex).trim();
                String lecPart = content.substring(commaIndex + 1).trim();
                if (chPart.startsWith("Ch ")) {
                    ch = chPart.substring(3).trim();
                }
                if (lecPart.startsWith("Lec ")) {
                    lec = lecPart.substring(4).trim();
                }
            }
            stopwatchChapterField.setText(ch);
            stopwatchLectureField.setText(lec);
        } else if (desc.startsWith("Revision: ")) {
            stopwatchActivityTypeCombo.setSelectedItem("Revision");
            String topic = desc.substring("Revision: ".length()).trim();
            selectOrAddRevisionTopic(topic);
        } else if (desc.startsWith("Test: ")) {
            stopwatchActivityTypeCombo.setSelectedItem("Test");
            String[] parsed = parseTestTypeAndName(desc);
            stopwatchTestTypeCombo.setSelectedItem(parsed[0]);
            stopwatchTestNameField.setText("-".equals(parsed[1]) ? "" : parsed[1]);
            if (isMultiSubjectTestMode()) {
                String multiSub = resumedSession != null ? resumedSession.getSubject() : stopwatchSubject;
                setMultiSubjectsFromString(multiSub);
            }
            updateTestModeFields();
        } else {
            stopwatchActivityTypeCombo.setSelectedItem("General");
            stopwatchActivityField.setText(desc);
        }
        } finally {
            isUpdatingLectureFields = false;
        }
    }

    private void autoPopulateLectureForChapter(String chapterText) {
        if (stopwatchStarted || isUpdatingLectureFields) {
            return;
        }
        if (!"Lecture".equals(stopwatchActivityTypeCombo.getSelectedItem())) {
            return;
        }
        String chInput = chapterText == null ? "" : chapterText.trim();
        if (chInput.isEmpty()) {
            return;
        }
        String subject = (String) stopwatchSubjectCombo.getSelectedItem();
        if (subject == null || subject.isBlank()) {
            return;
        }

        isUpdatingLectureFields = true;
        try {
            List<SessionRecord> all = storageService.loadSessions();
            for (int i = all.size() - 1; i >= 0; i--) {
                SessionRecord s = all.get(i);
                if (subject.equalsIgnoreCase(s.getSubject())) {
                    String desc = s.getDescription();
                    if (desc != null && desc.startsWith("Lecture: ")) {
                        String content = desc.substring("Lecture: ".length());
                        int commaIdx = content.indexOf(',');
                        String ch = "";
                        String lec = "";
                        if (commaIdx != -1) {
                            String chPart = content.substring(0, commaIdx).trim();
                            String lecPart = content.substring(commaIdx + 1).trim();
                            if (chPart.startsWith("Ch ")) ch = chPart.substring(3).trim();
                            if (lecPart.startsWith("Lec ")) lec = lecPart.substring(4).trim();
                        }
                        if (ch.equalsIgnoreCase(chInput)) {
                            String nextLec = "1";
                            if (!lec.isEmpty()) {
                                try {
                                    nextLec = String.valueOf(Integer.parseInt(lec) + 1);
                                } catch (NumberFormatException ignored) {
                                    nextLec = lec;
                                }
                            }
                            stopwatchLectureField.setText(nextLec);
                            return;
                        }
                    }
                }
            }
            // New chapter for this subject: start from lecture 1
            stopwatchLectureField.setText("1");
        } finally {
            isUpdatingLectureFields = false;
        }
    }

    private void autoPopulateNextLectureFields() {
        if (stopwatchStarted) {
            return;
        }
        isUpdatingLectureFields = true;
        try {
            String subject = (String) stopwatchSubjectCombo.getSelectedItem();
            if (subject == null || subject.isBlank()) {
                stopwatchChapterField.setText("");
                stopwatchLectureField.setText("");
                return;
            }
            List<SessionRecord> all = storageService.loadSessions();
            for (int i = all.size() - 1; i >= 0; i--) {
                SessionRecord s = all.get(i);
                if (subject.equalsIgnoreCase(s.getSubject())) {
                    String desc = s.getDescription();
                    if (desc != null && desc.startsWith("Lecture: ")) {
                        String content = desc.substring("Lecture: ".length());
                        int commaIdx = content.indexOf(',');
                        String ch = "";
                        String lec = "";
                        if (commaIdx != -1) {
                            String chPart = content.substring(0, commaIdx).trim();
                            String lecPart = content.substring(commaIdx + 1).trim();
                            if (chPart.startsWith("Ch ")) ch = chPart.substring(3).trim();
                            if (lecPart.startsWith("Lec ")) lec = lecPart.substring(4).trim();
                        }
                        String nextLec = lec;
                        if (!lec.isEmpty()) {
                            try {
                                nextLec = String.valueOf(Integer.parseInt(lec) + 1);
                            } catch (NumberFormatException ignored) {}
                        } else {
                            nextLec = "1";
                        }
                        stopwatchChapterField.setText(ch.isEmpty() ? "1" : ch);
                        stopwatchLectureField.setText(nextLec);
                        return;
                    }
                }
            }
            stopwatchChapterField.setText("1");
            stopwatchLectureField.setText("1");
        } finally {
            isUpdatingLectureFields = false;
        }
    }

    private String getTodaySubjectStats(String subject) {
        if (subject == null || subject.trim().isEmpty() || "-".equals(subject.trim())) {
            return "Today: 0m • Pauses: " + currentSessionPauseCount;
        }
        LocalDate today = studyDayService.getCurrentStudyDate();
        List<SessionRecord> all = storageService.loadSessions();
        long totalSecToday = 0;
        for (SessionRecord s : all) {
            if (s.getStartTime() != null && subject.equalsIgnoreCase(s.getSubject())) {
                for (SessionAllocation alloc : studyDayService.allocateSession(s)) {
                    if (alloc.getStudyDate().equals(today)) {
                        totalSecToday += alloc.getAllocatedActiveSeconds();
                    }
                }
            }
        }
        long minutes = totalSecToday / 60;
        String timeStr = minutes >= 60 ? String.format("%dh %02dm", minutes / 60, minutes % 60) : (minutes + "m");
        return "Today: " + timeStr + " • Pauses: " + currentSessionPauseCount;
    }

    private void updateStopwatchSessionDetails() {
        String selSub = stopwatchStarted ? stopwatchSubject : getEffectiveStopwatchSubject();
        stopwatchSubjectLabel.setText(selSub != null && !selSub.isEmpty() ? selSub : "-");

        String activityType = (String) stopwatchActivityTypeCombo.getSelectedItem();
        if (activityType == null) {
            activityType = "General";
        }

        String detail = "";
        if ("Questions".equals(activityType)) {
            String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
            Object selectedObj = stopwatchQuestionDescCombo.getSelectedItem();
            String qDesc = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : selectedObj.toString().trim();
            detail = "Activity: Questions (" + (qType != null ? qType : "Questions");
            if (!qDesc.isEmpty()) {
                detail += " • " + qDesc;
            }
            detail += ")";
        } else if ("Lecture".equals(activityType)) {
            String ch = stopwatchChapterField.getText().trim();
            String lec = stopwatchLectureField.getText().trim();
            detail = "Activity: Lecture";
            if (!ch.isEmpty()) detail += " • Ch " + ch;
            if (!lec.isEmpty()) detail += " • Lec " + lec;
        } else if ("Revision".equals(activityType)) {
            Object selectedObj = stopwatchRevisionTopicCombo.getSelectedItem();
            String topic = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : selectedObj.toString().trim();
            detail = "Activity: Revision";
            if (!topic.isEmpty()) {
                detail += " • " + topic;
            }
        } else if ("Test".equals(activityType)) {
            String testType = (String) stopwatchTestTypeCombo.getSelectedItem();
            String testName = getEffectiveStopwatchTestTopics();
            detail = "Activity: Test (" + (testType != null ? testType : "Test");
            if (!testName.isEmpty()) {
                detail += " • " + testName;
            }
            detail += ")";
        } else {
            String desc = stopwatchActivityField.getText().trim();
            detail = "Activity: General";
            if (!desc.isEmpty()) {
                detail += " • " + desc;
            }
        }

        stopwatchDetailLabel.setText(detail);
        stopwatchStatsLabel.setText(getTodaySubjectStats(selSub));
    }

    private void updateTimerSessionDetails() {
        String selSub = (String) timerSubjectCombo.getSelectedItem();
        timerSubjectLabel.setText(selSub != null && !selSub.isEmpty() ? selSub : "-");
        timerStatsLabel.setText(getTodaySubjectStats(selSub));
    }

    public void startStopwatch() {
        if (subjects.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Add at least one subject in the Subjects tab first.", "No Subjects", JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (!stopwatchStarted) {
            String selectedSubject = getEffectiveStopwatchSubject();

            if (selectedSubject == null || selectedSubject.trim().isEmpty()) {
                JOptionPane.showMessageDialog(this,
                    isMultiSubjectTestMode()
                        ? "Select at least one subject before starting the test."
                        : "Select a subject from the list before starting stopwatch.",
                    "No Subject Selected",
                    JOptionPane.WARNING_MESSAGE);
                return;
            }

            stopwatchSubject = selectedSubject;
            if (resumedSession != null) {
                if (resumedSession.getType() == SessionRecord.SessionType.STOPWATCH) {
                    stopwatchSessionStart = resumedSession.getStartTime();
                    stopwatchElapsedMillis = resumedSession.getDurationSeconds() * 1000;
                } else {
                    resumedSession = null;
                    stopwatchSessionStart = LocalDateTime.now();
                    stopwatchElapsedMillis = 0;
                }
            } else {
                stopwatchSessionStart = LocalDateTime.now();
                stopwatchElapsedMillis = 0;
            }
            stopwatchStarted = true;
            stopwatchBreakNotificationSent = false;
            currentSessionPauseCount = 0;
            updateStopwatchSessionDetails();
        }

        if (!stopwatchRunning) {
            stopwatchStartNano = System.nanoTime();
            stopwatchRunning = true;
            stopwatchUiTimer.setDelay("ANALOG".equalsIgnoreCase(stopwatchStyle) ? 30 : 100);
            stopwatchUiTimer.start();
            updateStopwatchButtons();
            updateStopwatchSessionDetails();
            persistCurrentActiveSession();
        }
    }

    public void togglePauseStopwatch() {
        if (!stopwatchStarted) {
            return;
        }

        if (stopwatchRunning) {
            pauseStopwatch();
        } else {
            stopwatchStartNano = System.nanoTime();
            stopwatchRunning = true;
            stopwatchUiTimer.setDelay("ANALOG".equalsIgnoreCase(stopwatchStyle) ? 30 : 100);
            stopwatchUiTimer.start();
            updateStopwatchButtons();
            updateStopwatchSessionDetails();
            persistCurrentActiveSession();
        }
    }

    private void pauseStopwatch() {
        if (!stopwatchRunning) {
            return;
        }

        stopwatchElapsedMillis += (System.nanoTime() - stopwatchStartNano) / 1_000_000;
        stopwatchRunning = false;
        stopwatchUiTimer.stop();
        currentSessionPauseCount++;
        updateStopwatchDisplay();
        updateStopwatchButtons();
        updateStopwatchSessionDetails();
        persistCurrentActiveSession();
    }

    public void stopAndLogStopwatch() {
        if (!stopwatchStarted) {
            return;
        }

        if (stopwatchRunning) {
            stopwatchElapsedMillis += (System.nanoTime() - stopwatchStartNano) / 1_000_000;
            stopwatchRunning = false;
            stopwatchUiTimer.stop();
        }

        long durationSeconds = Math.max(1, stopwatchElapsedMillis / 1000);
        LocalDateTime end = LocalDateTime.now();

        String activityType = (String) stopwatchActivityTypeCombo.getSelectedItem();
        String activityDetail = "";
        int questionsSolved = 0;

        if ("General".equals(activityType)) {
            activityDetail = stopwatchActivityField.getText().trim();
        } else if ("Questions".equals(activityType)) {
            String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
            Object selectedObj = stopwatchQuestionDescCombo.getSelectedItem();
            String qDesc = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : ((String) selectedObj).trim();
            if (!qDesc.isEmpty() && qType != null) {
                String subject = (String) stopwatchSubjectCombo.getSelectedItem();
                if (subject == null) subject = "";
                storageService.saveLastQuestionDesc(qType, subject, qDesc);
            }
            if ("Practice Book Questions".equals(qType) || "Previous Year Questions".equals(qType)) {
                while (true) {
                    String input = JOptionPane.showInputDialog(
                        this,
                        "Enter number of questions solved during this session:",
                        "Questions Solved",
                        JOptionPane.QUESTION_MESSAGE
                    );
                    if (input == null) {
                        break; // Cancelled
                    }
                    String trimmed = input.trim();
                    if (trimmed.isEmpty()) {
                        break; // Empty
                    }
                    try {
                        questionsSolved = Integer.parseInt(trimmed);
                        if (questionsSolved >= 0) {
                            break;
                        } else {
                            JOptionPane.showMessageDialog(this, "Please enter a non-negative integer.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                        }
                    } catch (NumberFormatException e) {
                        JOptionPane.showMessageDialog(this, "Please enter a valid integer.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                    }
                }
                if (questionsSolved > 0) {
                    double avgTimeSec = (double) durationSeconds / questionsSolved;
                    String avgTimeStr = formatAvgQTime(avgTimeSec);
                    activityDetail = "Questions: " + qType + (qDesc.isEmpty() ? "" : ", " + qDesc)
                                     + " (Solved: " + questionsSolved + ", Avg Time: " + avgTimeStr + ")";
                } else {
                    activityDetail = "Questions: " + qType + (qDesc.isEmpty() ? "" : ", " + qDesc);
                }
            } else {
                activityDetail = "Questions: " + qType + (qDesc.isEmpty() ? "" : ", " + qDesc);
            }
        } else if ("Lecture".equals(activityType)) {
            String ch = stopwatchChapterField.getText().trim();
            String lec = stopwatchLectureField.getText().trim();
            activityDetail = "Lecture: Ch " + ch + ", Lec " + lec;
        } else if ("Revision".equals(activityType)) {
            Object selectedObj = stopwatchRevisionTopicCombo.getSelectedItem();
            String topic = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : ((String) selectedObj).trim();
            if (!topic.isEmpty()) {
                String subject = (String) stopwatchSubjectCombo.getSelectedItem();
                if (subject == null) subject = "";
                storageService.saveLastRevisionTopic(subject, topic);
            }
            activityDetail = "Revision: " + topic;
        } else if ("Test".equals(activityType)) {
            String testType = (String) stopwatchTestTypeCombo.getSelectedItem();
            if (testType == null) testType = "Topic-wise Test";
            String testName = getEffectiveStopwatchTestTopics();
            int asked = 0;
            int attempted = 0;
            int correct = 0;
            double totalMarks = 0.0;
            double obtainedMarks = 0.0;
            double negativeMarks = 0.0;
            boolean hasMarks = false;

            while (true) {
                JPanel promptPanel = new JPanel(new GridLayout(6, 2, 8, 8));
                JTextField askedField = new JTextField(8);
                JTextField attemptedField = new JTextField(8);
                JTextField correctField = new JTextField(8);
                JTextField totalMarksField = new JTextField(8);
                JTextField obtainedMarksField = new JTextField(8);
                JTextField negativeMarksField = new JTextField(8);
                promptPanel.add(new JLabel("Number of Questions Asked:"));
                promptPanel.add(askedField);
                promptPanel.add(new JLabel("Total Attempted Questions:"));
                promptPanel.add(attemptedField);
                promptPanel.add(new JLabel("Number of Questions Correct:"));
                promptPanel.add(correctField);
                promptPanel.add(new JLabel("Total Marks:"));
                promptPanel.add(totalMarksField);
                promptPanel.add(new JLabel("Obtained Marks:"));
                promptPanel.add(obtainedMarksField);
                promptPanel.add(new JLabel("Negative Marks:"));
                promptPanel.add(negativeMarksField);

                int res = JOptionPane.showConfirmDialog(
                    this,
                    promptPanel,
                    "Test Results",
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.QUESTION_MESSAGE
                );
                if (res != JOptionPane.OK_OPTION) {
                    break;
                }
                String aStr = askedField.getText().trim();
                String attStr = attemptedField.getText().trim();
                String cStr = correctField.getText().trim();
                String tmStr = totalMarksField.getText().trim();
                String omStr = obtainedMarksField.getText().trim();
                String nmStr = negativeMarksField.getText().trim();
                if (aStr.isEmpty() && attStr.isEmpty() && cStr.isEmpty() && tmStr.isEmpty() && omStr.isEmpty() && nmStr.isEmpty()) {
                    break;
                }
                try {
                    asked = aStr.isEmpty() ? 0 : Integer.parseInt(aStr);
                    attempted = attStr.isEmpty() ? 0 : Integer.parseInt(attStr);
                    correct = cStr.isEmpty() ? 0 : Integer.parseInt(cStr);
                    totalMarks = tmStr.isEmpty() ? 0.0 : Double.parseDouble(tmStr);
                    obtainedMarks = omStr.isEmpty() ? 0.0 : Double.parseDouble(omStr);
                    negativeMarks = nmStr.isEmpty() ? 0.0 : Double.parseDouble(nmStr);
                    hasMarks = !tmStr.isEmpty() || !omStr.isEmpty() || !nmStr.isEmpty();

                    if (asked < 0 || attempted < 0 || correct < 0 || totalMarks < 0 || negativeMarks < 0) {
                        JOptionPane.showMessageDialog(this, "Counts, Total Marks, and Negative Marks cannot be negative.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                        continue;
                    }
                    if (asked > 0 && attempted > asked) {
                        JOptionPane.showMessageDialog(this, "Attempted questions cannot exceed questions asked.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                        continue;
                    }
                    if (attempted > 0 && correct > attempted) {
                        JOptionPane.showMessageDialog(this, "Questions correct cannot exceed attempted questions.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                        continue;
                    }
                    if (asked > 0 && correct > asked) {
                        JOptionPane.showMessageDialog(this, "Questions correct cannot exceed questions asked.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                        continue;
                    }
                    if (totalMarks > 0 && obtainedMarks > totalMarks) {
                        JOptionPane.showMessageDialog(this, "Obtained marks cannot exceed total marks.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                        continue;
                    }
                    break;
                } catch (NumberFormatException ex) {
                    JOptionPane.showMessageDialog(this, "Please enter valid numbers.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                }
            }

            if (resumedSession != null && resumedSession.getType() == SessionRecord.SessionType.STOPWATCH) {
                TestMetrics prev = parseTestMetricsFull(resumedSession.getDescription());
                asked += prev.asked;
                attempted += prev.attempted;
                correct += prev.correct;
                if (prev.hasMarks) {
                    totalMarks += prev.totalMarks;
                    obtainedMarks += prev.obtainedMarks;
                    negativeMarks += prev.negativeMarks;
                    hasMarks = true;
                }
            }
            questionsSolved = asked;
            String base = "Test: " + testType + (testName.isEmpty() ? "" : ", " + testName);
            if (asked > 0 || attempted > 0 || hasMarks) {
                int accDenom = attempted > 0 ? attempted : asked;
                StringBuilder meta = new StringBuilder();
                meta.append(" (Asked: ").append(asked);
                if (attempted > 0) meta.append(", Attempted: ").append(attempted);
                meta.append(", Correct: ").append(correct);
                if (hasMarks) {
                    meta.append(", Marks: ").append(formatMarkValue(obtainedMarks)).append("/").append(formatMarkValue(totalMarks));
                    meta.append(", Neg: ").append(formatMarkValue(negativeMarks));
                }
                if (accDenom > 0) {
                    double accuracy = (correct * 100.0) / accDenom;
                    String avgTimeStr = formatAvgQTime((double) durationSeconds / accDenom);
                    meta.append(String.format(java.util.Locale.US, ", Acc: %.1f%%, Avg: %s", accuracy, avgTimeStr));
                }
                meta.append(")");
                activityDetail = base + meta.toString();
            } else {
                activityDetail = base;
            }
        }

        if (resumedSession != null && resumedSession.getType() == SessionRecord.SessionType.STOPWATCH) {
            List<SessionRecord> allSessions = storageService.loadSessions();
            boolean updated = false;
            for (int i = 0; i < allSessions.size(); i++) {
                SessionRecord s = allSessions.get(i);
                if (s.getStartTime().equals(resumedSession.getStartTime()) &&
                    s.getSubject().equalsIgnoreCase(resumedSession.getSubject()) &&
                    s.getType() == resumedSession.getType()) {
                    int totalPauses = resumedSession.getPauseCount() + currentSessionPauseCount;
                    int totalQuestions = resumedSession.getQuestionsSolved() + questionsSolved;
                    
                    if (totalQuestions > 0) {
                        double avgTimeSec = (double) durationSeconds / totalQuestions;
                        String avgTimeStr = formatAvgQTime(avgTimeSec);
                        String cleanDetail = activityDetail;
                        int idx = cleanDetail.indexOf(" (Solved:");
                        if (idx != -1) {
                            cleanDetail = cleanDetail.substring(0, idx);
                        }
                        activityDetail = cleanDetail + " (Solved: " + totalQuestions + ", Avg Time: " + avgTimeStr + ")";
                    }
                    
                    allSessions.set(i, new SessionRecord(
                        SessionRecord.SessionType.STOPWATCH,
                        stopwatchSubject,
                        stopwatchSessionStart,
                        end,
                        durationSeconds,
                        activityDetail,
                        totalPauses,
                        totalQuestions
                    ));
                    updated = true;
                    break;
                }
            }
            if (updated) {
                storageService.saveSessions(allSessions);
            } else {
                storageService.appendSession(new SessionRecord(
                    SessionRecord.SessionType.STOPWATCH,
                    stopwatchSubject,
                    stopwatchSessionStart,
                    end,
                    durationSeconds,
                    activityDetail,
                    currentSessionPauseCount,
                    questionsSolved
                ));
            }
            resumedSession = null;
        } else {
            storageService.appendSession(new SessionRecord(
                SessionRecord.SessionType.STOPWATCH,
                stopwatchSubject,
                stopwatchSessionStart,
                end,
                durationSeconds,
                activityDetail,
                currentSessionPauseCount,
                questionsSolved
            ));
        }

        refreshSessionsTable();
        refreshExportAvailability();
        notifySessionLogged(durationSeconds);
        resetStopwatch();
        JOptionPane.showMessageDialog(this, "Stopwatch session logged.", "Saved", JOptionPane.INFORMATION_MESSAGE);
    }

    public void resetStopwatch() {
        stopwatchRunning = false;
        stopwatchStarted = false;
        stopwatchElapsedMillis = 0;
        stopwatchStartNano = 0;
        stopwatchSubject = null;
        stopwatchSessionStart = null;
        resumedSession = null;
        currentSessionPauseCount = 0;
        stopwatchBreakNotificationSent = false;
        stopwatchUiTimer.stop();
        stopwatchTimeLabel.setText("00:00:00");
        chronographDialPanel.setElapsedMillis(0);
        stopwatchActivityField.setText("");
        stopwatchChapterField.setText("");
        stopwatchLectureField.setText("");
        stopwatchQuestionDescCombo.setSelectedIndex(-1);
        stopwatchRevisionTopicCombo.setSelectedIndex(-1);
        stopwatchTestNameField.setText("");
        stopwatchTestTypeCombo.setSelectedIndex(0);
        stopwatchActivityTypeCombo.setSelectedIndex(0);
        stopwatchQuestionTypeCombo.setSelectedIndex(0);
        updateStopwatchButtons();
        updateStopwatchSessionDetails();
        storageService.clearActiveSessionState();
    }

    public void setStopwatchDisplayStyle(String style) {
        if (style == null || (!"ANALOG".equalsIgnoreCase(style) && !"DIGITAL".equalsIgnoreCase(style))) {
            style = "DIGITAL";
        }
        this.stopwatchStyle = style.toUpperCase();
        storageService.saveStopwatchDisplayStyle(this.stopwatchStyle);

        boolean isAnalog = "ANALOG".equalsIgnoreCase(this.stopwatchStyle);
        if (stopwatchStyleToggleButton != null) {
            stopwatchStyleToggleButton.setText(isAnalog ? "Digital View" : "Analog View");
            stopwatchStyleToggleButton.setToolTipText(isAnalog ? "Switch to digital digital clock readout" : "Switch to mechanical chronograph dial");
        }

        if (stopwatchCenterCard != null && stopwatchCenterCard.getLayout() instanceof java.awt.CardLayout) {
            java.awt.CardLayout cl = (java.awt.CardLayout) stopwatchCenterCard.getLayout();
            cl.show(stopwatchCenterCard, this.stopwatchStyle);
            stopwatchCenterCard.revalidate();
            stopwatchCenterCard.repaint();
        }

        updateTimeLabelsFontSize();

        if (isAnalog && stopwatchRunning) {
            stopwatchUiTimer.setDelay(30);
        } else {
            stopwatchUiTimer.setDelay(100);
        }

        updateStopwatchDisplay();
    }

    private void updateStopwatchDisplay() {
        long elapsed = stopwatchElapsedMillis;
        if (stopwatchRunning) {
            elapsed += (System.nanoTime() - stopwatchStartNano) / 1_000_000;
        }

        long totalSeconds = elapsed / 1000;
        
        // 50-min break reminder (3000 seconds)
        if (totalSeconds >= 3000 && !stopwatchBreakNotificationSent) {
            if (storageService.loadBreakRemindersEnabled()) {
                sendNotification("Take a Break!", "You've been tracking for 50 minutes. Time to stretch and rest your eyes!", TrayIcon.MessageType.INFO);
            }
            stopwatchBreakNotificationSent = true;
        }

        checkGoalAchievement(totalSeconds);

        String formatted = formatDuration(totalSeconds);
        stopwatchTimeLabel.setText(formatted);
        chronographDialPanel.setElapsedMillis(elapsed);
    }

    private void updateStopwatchButtons() {
        stopwatchStartButton.setEnabled(!stopwatchRunning);
        stopwatchPauseResumeButton.setEnabled(stopwatchStarted);
        stopwatchPauseResumeButton.setText(stopwatchRunning ? "Pause" : "Resume");
        stopwatchStopButton.setEnabled(stopwatchStarted);
        stopwatchResetButton.setEnabled(stopwatchStarted);
        stopwatchSubjectCombo.setEnabled(!stopwatchStarted);
        stopwatchMultiSubjectBtn.setEnabled(!stopwatchStarted);
        stopwatchActivityTypeCombo.setEnabled(!stopwatchStarted);
        stopwatchActivityField.setEnabled(!stopwatchStarted);
        stopwatchQuestionTypeCombo.setEnabled(!stopwatchStarted);
        stopwatchQuestionDescCombo.setEnabled(!stopwatchStarted);
        stopwatchChapterField.setEnabled(!stopwatchStarted);
        stopwatchLectureField.setEnabled(!stopwatchStarted);
        stopwatchRevisionTopicCombo.setEnabled(!stopwatchStarted);
        stopwatchTestTypeCombo.setEnabled(!stopwatchStarted);
        stopwatchTestNameField.setEnabled(!stopwatchStarted);
    }

    public void startTimer() {
        if (!timerStarted) {
            long h = (Integer) hoursSpinner.getValue();
            long m = (Integer) minutesSpinner.getValue();
            long s = (Integer) secondsSpinner.getValue();
            timerTotalSeconds = h * 3600 + m * 60 + s;
            timerRemainingSeconds = timerTotalSeconds;

            if (timerTotalSeconds <= 0) {
                JOptionPane.showMessageDialog(this, "Set a time greater than 00:00:00.", "Invalid Time", JOptionPane.WARNING_MESSAGE);
                return;
            }

            if (resumedSession != null) {
                if (resumedSession.getType() == SessionRecord.SessionType.TIMER) {
                    timerSessionStart = resumedSession.getStartTime();
                } else {
                    resumedSession = null;
                    timerSessionStart = LocalDateTime.now();
                }
            } else {
                timerSessionStart = LocalDateTime.now();
            }
            timerStarted = true;
            timerBreakNotificationSent = false;
            currentSessionPauseCount = 0;
            updateTimerSessionDetails();
        }

        if (!timerRunning) {
            timerRunning = true;
            timerTick.start();
            updateTimerButtons();
            updateTimerSessionDetails();
            persistCurrentActiveSession();
        }
    }

    public void togglePauseTimer() {
        if (!timerStarted) {
            return;
        }

        timerRunning = !timerRunning;
        if (timerRunning) {
            timerTick.start();
        } else {
            timerTick.stop();
            currentSessionPauseCount++;
        }
        updateTimerButtons();
        updateTimerSessionDetails();
        persistCurrentActiveSession();
    }

    public void stopTimer() {
        if (!timerStarted) {
            return;
        }

        if (timerRunning) {
            timerTick.stop();
            timerRunning = false;
        }

        long elapsed = timerTotalSeconds - timerRemainingSeconds;
        if (elapsed > 0) {
            logTimerSession(elapsed);
            notifySessionLogged(elapsed);
            JOptionPane.showMessageDialog(this, "Timer session logged.", "Saved", JOptionPane.INFORMATION_MESSAGE);
        }

        resetTimer();
    }

    public void resetTimer() {
        timerTick.stop();
        timerRunning = false;
        timerStarted = false;
        timerTotalSeconds = 0;
        timerRemainingSeconds = 0;
        timerSessionStart = null;
        resumedSession = null;
        currentSessionPauseCount = 0;
        timerBreakNotificationSent = false;
        timerTimeLabel.setText("00:00:00");
        updateTimerButtons();
        updateTimerSessionDetails();
        storageService.clearActiveSessionState();
    }

    private void onTimerTick() {
        if (!timerRunning) {
            return;
        }

        timerRemainingSeconds--;
        
        long elapsedSec = timerTotalSeconds - timerRemainingSeconds;
        if (elapsedSec >= 3000 && !timerBreakNotificationSent) {
            if (storageService.loadBreakRemindersEnabled()) {
                sendNotification("Take a Break!", "You've been tracking for 50 minutes. Time to stretch and rest your eyes!", TrayIcon.MessageType.INFO);
            }
            timerBreakNotificationSent = true;
        }

        checkGoalAchievement(elapsedSec);

        String formatted = formatDuration(Math.max(0, timerRemainingSeconds));
        timerTimeLabel.setText(formatted);

        if (timerRemainingSeconds <= 0) {
            timerTick.stop();
            timerRunning = false;
            long elapsed = timerTotalSeconds;
            logTimerSession(elapsed);
            notifySessionLogged(elapsed);
            JOptionPane.showMessageDialog(this, "Timer finished and session logged.", "Completed", JOptionPane.INFORMATION_MESSAGE);
            resetTimer();
        }
    }

    private void logTimerSession(long elapsedSeconds) {
        String subject = (String) timerSubjectCombo.getSelectedItem();
        if (subject == null || subject.isBlank()) {
            subject = "General";
        }

        if (resumedSession != null && resumedSession.getType() == SessionRecord.SessionType.TIMER) {
            List<SessionRecord> allSessions = storageService.loadSessions();
            boolean updated = false;
            for (int i = 0; i < allSessions.size(); i++) {
                SessionRecord s = allSessions.get(i);
                if (s.getStartTime().equals(resumedSession.getStartTime()) &&
                    s.getSubject().equalsIgnoreCase(resumedSession.getSubject()) &&
                    s.getType() == resumedSession.getType()) {
                    long newDuration = resumedSession.getDurationSeconds() + elapsedSeconds;
                    int totalPauses = resumedSession.getPauseCount() + currentSessionPauseCount;
                    allSessions.set(i, new SessionRecord(
                        SessionRecord.SessionType.TIMER,
                        subject,
                        timerSessionStart,
                        LocalDateTime.now(),
                        newDuration,
                        resumedSession.getDescription(),
                        totalPauses
                    ));
                    updated = true;
                    break;
                }
            }
            if (updated) {
                storageService.saveSessions(allSessions);
            } else {
                storageService.appendSession(new SessionRecord(
                    SessionRecord.SessionType.TIMER,
                    subject,
                    timerSessionStart != null ? timerSessionStart : LocalDateTime.now(),
                    LocalDateTime.now(),
                    elapsedSeconds,
                    resumedSession.getDescription(),
                    currentSessionPauseCount
                ));
            }
            resumedSession = null;
        } else {
            storageService.appendSession(new SessionRecord(
                SessionRecord.SessionType.TIMER,
                subject,
                timerSessionStart != null ? timerSessionStart : LocalDateTime.now(),
                LocalDateTime.now(),
                elapsedSeconds,
                "",
                currentSessionPauseCount
            ));
        }

        refreshSessionsTable();
        refreshExportAvailability();
    }

    private void refreshSessionsTable() {
        sessionsTableModel.setRowCount(0);

        List<SessionRecord> rawSessions = storageService.loadSessions();
        
        String selectedSubject = logsSubjectFilterCombo != null ? (String) logsSubjectFilterCombo.getSelectedItem() : "All Subjects";
        String selectedMode = logsModeFilterCombo != null ? (String) logsModeFilterCombo.getSelectedItem() : "All Modes";
        String datePeriod = logsDateFilterCombo != null ? (String) logsDateFilterCombo.getSelectedItem() : "All Dates";
        if (datePeriod == null) datePeriod = "All Dates";

        java.time.format.DateTimeFormatter customLabelFormatter = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);

        if ("Custom Range...".equals(datePeriod)) {
            DateRange dr = promptDateRange("Select Log Date Range", LocalDate.now().minusDays(7), LocalDate.now());
            if (dr != null) {
                customLogsStartDate = dr.startDate;
                customLogsEndDate = dr.endDate;
                String customLabel = "Custom: " + dr.startDate.format(customLabelFormatter) + " to " + dr.endDate.format(customLabelFormatter);
                
                // Temporarily disable action listener of combobox to avoid infinite loops
                java.awt.event.ActionListener[] listeners = logsDateFilterCombo.getActionListeners();
                for (java.awt.event.ActionListener l : listeners) {
                    logsDateFilterCombo.removeActionListener(l);
                }
                
                // Remove existing custom items starting with "Custom: "
                for (int i = 0; i < logsDateFilterCombo.getItemCount(); i++) {
                    String item = logsDateFilterCombo.getItemAt(i);
                    if (item != null && item.startsWith("Custom: ")) {
                        logsDateFilterCombo.removeItemAt(i);
                        break;
                    }
                }
                
                // Insert new custom item before "Custom Range..."
                int insertIndex = logsDateFilterCombo.getItemCount() - 1; // before "Custom Range..."
                logsDateFilterCombo.insertItemAt(customLabel, insertIndex);
                logsDateFilterCombo.setSelectedItem(customLabel);
                previousLogsDatePeriod = customLabel;
                
                // Re-enable action listeners
                for (java.awt.event.ActionListener l : listeners) {
                    logsDateFilterCombo.addActionListener(l);
                }
                
                datePeriod = customLabel;
            } else {
                // User cancelled, revert to previous selection
                java.awt.event.ActionListener[] listeners = logsDateFilterCombo.getActionListeners();
                for (java.awt.event.ActionListener l : listeners) {
                    logsDateFilterCombo.removeActionListener(l);
                }
                logsDateFilterCombo.setSelectedItem(previousLogsDatePeriod);
                for (java.awt.event.ActionListener l : listeners) {
                    logsDateFilterCombo.addActionListener(l);
                }
                return;
            }
        } else if (!datePeriod.startsWith("Custom: ")) {
            previousLogsDatePeriod = datePeriod;
            customLogsStartDate = null;
            customLogsEndDate = null;
        } else {
            // It is the custom label, extract dates
            try {
                String datesPart = datePeriod.substring("Custom: ".length());
                String[] parts = datesPart.split(" to ");
                customLogsStartDate = LocalDate.parse(parts[0], customLabelFormatter);
                customLogsEndDate = LocalDate.parse(parts[1], customLabelFormatter);
            } catch (Exception e) {
                customLogsStartDate = null;
                customLogsEndDate = null;
            }
        }

        String searchKeyword = logsSearchField != null ? logsSearchField.getText().trim().toLowerCase() : "";

        java.time.format.DateTimeFormatter dateFormatter = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);
        java.time.format.DateTimeFormatter timeFormatter = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.MEDIUM);

        final String finalDatePeriod = datePeriod;

        List<SessionRecord> sessions = rawSessions.stream()
            .filter(session -> {
                // Filter by Subject
                if (selectedSubject != null && !selectedSubject.equals("All Subjects")) {
                    if (!session.getSubject().equalsIgnoreCase(selectedSubject)) {
                        return false;
                    }
                }
                // Filter by Mode
                if (selectedMode != null && !selectedMode.equals("All Modes")) {
                    if (selectedMode.equalsIgnoreCase("Stopwatch") && session.getType() != SessionRecord.SessionType.STOPWATCH) {
                        return false;
                    }
                    if (selectedMode.equalsIgnoreCase("Timer") && session.getType() != SessionRecord.SessionType.TIMER) {
                        return false;
                    }
                }
                // Filter by Date Period
                if (finalDatePeriod != null && !finalDatePeriod.equals("All Dates")) {
                    LocalDate sDate = session.getStartTime().toLocalDate();
                    LocalDate today = LocalDate.now();
                    switch (finalDatePeriod) {
                        case "Today":
                            if (!sDate.equals(today)) return false;
                            break;
                        case "Yesterday":
                            if (!sDate.equals(today.minusDays(1))) return false;
                            break;
                        case "This Week":
                            LocalDate startOfWeek = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
                            if (sDate.isBefore(startOfWeek) || sDate.isAfter(today)) return false;
                            break;
                        case "This Month":
                            if (sDate.getYear() != today.getYear() || sDate.getMonth() != today.getMonth()) return false;
                            break;
                        default:
                            if (finalDatePeriod.startsWith("Custom: ") && customLogsStartDate != null && customLogsEndDate != null) {
                                if (sDate.isBefore(customLogsStartDate) || sDate.isAfter(customLogsEndDate)) return false;
                            }
                            break;
                    }
                }
                // Filter by search query on description
                if (!searchKeyword.isEmpty()) {
                    String desc = session.getDescription().toLowerCase();
                    if (!desc.contains(searchKeyword)) {
                        return false;
                    }
                }
                // Filter by column checklists
                for (java.util.Map.Entry<Integer, java.util.Set<String>> entry : columnFilters.entrySet()) {
                    int col = entry.getKey();
                    java.util.Set<String> allowedValues = entry.getValue();
                    if (allowedValues != null) {
                        String value = getSessionValueForColumn(session, col, dateFormatter, timeFormatter);
                        if (!allowedValues.contains(value)) {
                            return false;
                        }
                    }
                }
                return true;
            })
            .collect(Collectors.toList());

        // Reverse to show newest (last logged) first by default
        java.util.Collections.reverse(sessions);

        // Update the displayed sessions reference
        displayedSessions.clear();
        displayedSessions.addAll(sessions);

        for (SessionRecord session : sessions) {
            String dateStr = getSessionValueForColumn(session, 0, dateFormatter, timeFormatter);
            String startTimeStr = session.getStartTime().toLocalTime().format(timeFormatter);
            String endTimeStr = session.getEndTime().toLocalTime().format(timeFormatter);
            sessionsTableModel.addRow(new Object[]{
                dateStr,
                session.getType().name(),
                session.getSubject(),
                session.getDescription(),
                startTimeStr,
                endTimeStr,
                formatDuration(session.getDurationSeconds())
            });
        }
        refreshAnalysis();
        refreshInsights();
        checkGoalAchievement(0);
        refreshStopwatchSubjects();
        refreshTimerSubjects();
    }

    private void persistSubjects() {
        storageService.saveSubjects(subjects);
        subjectsListModel.clear();
        subjects.stream().sorted(String::compareToIgnoreCase).forEach(subjectsListModel::addElement);
        refreshStopwatchSubjects();
        refreshTimerSubjects();
        refreshLogsSubjects();
    }

    public List<String> getSubjectsSortedByUsage() {
        List<SessionRecord> sessions = storageService.loadSessions();
        java.util.Map<String, Long> subjectUsage = new java.util.HashMap<>();
        for (SessionRecord session : sessions) {
            String sub = session.getSubject();
            subjectUsage.put(sub, subjectUsage.getOrDefault(sub, 0L) + session.getDurationSeconds());
        }

        List<String> sortedSubjects = new ArrayList<>(subjects);
        sortedSubjects.sort((a, b) -> {
            long usageA = subjectUsage.getOrDefault(a, 0L);
            long usageB = subjectUsage.getOrDefault(b, 0L);
            if (usageA != usageB) {
                return Long.compare(usageB, usageA); // Descending
            }
            return a.compareToIgnoreCase(b); // Alphabetical fallback
        });
        return sortedSubjects;
    }

    private void refreshStopwatchSubjects() {
        String previous = (String) stopwatchSubjectCombo.getSelectedItem();
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        List<String> sorted = getSubjectsSortedByUsage();
        for (String subject : sorted) {
            model.addElement(subject);
        }
        stopwatchSubjectCombo.setModel(model);

        if (previous != null && subjects.contains(previous)) {
            stopwatchSubjectCombo.setSelectedItem(previous);
        } else if (!subjects.isEmpty()) {
            stopwatchSubjectCombo.setSelectedIndex(0);
        }
        updateTimeLabelsFontSize();
        updateStopwatchSessionDetails();
    }

    private void refreshTimerSubjects() {
        String previous = (String) timerSubjectCombo.getSelectedItem();
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        List<String> sorted = getSubjectsSortedByUsage();
        for (String subject : sorted) {
            model.addElement(subject);
        }
        timerSubjectCombo.setModel(model);

        if (previous != null && subjects.contains(previous)) {
            timerSubjectCombo.setSelectedItem(previous);
        } else if (!subjects.isEmpty()) {
            timerSubjectCombo.setSelectedIndex(0);
        }
        updateTimeLabelsFontSize();
        updateTimerSessionDetails();
    }

    private void refreshLogsSubjects() {
        String previous = (String) logsSubjectFilterCombo.getSelectedItem();
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        model.addElement("All Subjects");
        List<String> sorted = getSubjectsSortedByUsage();
        for (String subject : sorted) {
            model.addElement(subject);
        }
        logsSubjectFilterCombo.setModel(model);

        if (previous != null) {
            logsSubjectFilterCombo.setSelectedItem(previous);
        } else {
            logsSubjectFilterCombo.setSelectedIndex(0);
        }
        refreshQuestionsSubjectFilterCombo();
    }

    private void refreshQuestionsSubjectFilterCombo() {
        if (questionsSubjectFilterCombo != null) {
            String previous = (String) questionsSubjectFilterCombo.getSelectedItem();
            DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
            model.addElement("All Subjects");
            List<String> sorted = getSubjectsSortedByUsage();
            for (String subject : sorted) {
                model.addElement(subject);
            }
            questionsSubjectFilterCombo.setModel(model);

            if (previous != null) {
                questionsSubjectFilterCombo.setSelectedItem(previous);
            } else {
                questionsSubjectFilterCombo.setSelectedIndex(0);
            }
        }

        if (activitySubjectFilterCombo != null) {
            String previous = (String) activitySubjectFilterCombo.getSelectedItem();
            DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
            model.addElement("All Subjects");
            List<String> sorted = getSubjectsSortedByUsage();
            for (String subject : sorted) {
                model.addElement(subject);
            }
            activitySubjectFilterCombo.setModel(model);

            if (previous != null) {
                activitySubjectFilterCombo.setSelectedItem(previous);
            } else {
                activitySubjectFilterCombo.setSelectedIndex(0);
            }
        }

        if (revisionSubjectFilterCombo != null) {
            String previous = (String) revisionSubjectFilterCombo.getSelectedItem();
            DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
            model.addElement("All Subjects");
            List<String> sorted = getSubjectsSortedByUsage();
            for (String subject : sorted) {
                model.addElement(subject);
            }
            revisionSubjectFilterCombo.setModel(model);

            if (previous != null) {
                revisionSubjectFilterCombo.setSelectedItem(previous);
            } else {
                revisionSubjectFilterCombo.setSelectedIndex(0);
            }
        }

        if (testSubjectFilterCombo != null) {
            String previous = (String) testSubjectFilterCombo.getSelectedItem();
            DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
            model.addElement("All Subjects");
            List<String> sorted = getSubjectsSortedByUsage();
            for (String subject : sorted) {
                model.addElement(subject);
            }
            testSubjectFilterCombo.setModel(model);

            if (previous != null) {
                testSubjectFilterCombo.setSelectedItem(previous);
            } else {
                testSubjectFilterCombo.setSelectedIndex(0);
            }
        }
    }

    private void refreshExportAvailability() {
        exportWeeklyButton.setEnabled(true);
        exportMonthlyButton.setEnabled(true);
        exportInfoLabel.setText("Export weekly reports (previous calendar week) or monthly reports (previous calendar month) on demand.");
    }

    private void exportWeeklyReport() {
        StudyDayRange range = studyDayService.resolvePeriod("Previous Completed Week");
        List<SessionRecord> allSessions = storageService.loadSessions();
        List<SessionAllocation> allocations = studyDayService.allocateSessions(allSessions, range);

        if (allocations.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                "No sessions found for the previous completed study week (" + range.getStartStudyDate() + " to " + range.getEndStudyDate() + ") to export.",
                "No Data",
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String fileName = "timelog-weekly-" + range.getStartStudyDate() + "_to_" + range.getEndStudyDate() + ".xlsx";
        Path outputFile = storageService.getAppDirectory().resolve(fileName);
        exportService.exportReport(outputFile, allSessions, studyDayService.getPreferences(), range);

        JOptionPane.showMessageDialog(this,
            "Exported report to:\n" + outputFile,
            "Export Complete",
            JOptionPane.INFORMATION_MESSAGE);
    }

    private void exportMonthlyReport() {
        StudyDayRange range = studyDayService.resolvePeriod("Previous Completed Month");
        List<SessionRecord> allSessions = storageService.loadSessions();
        List<SessionAllocation> allocations = studyDayService.allocateSessions(allSessions, range);

        if (allocations.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                "No sessions found for previous completed study month (" + range.getStartStudyDate() + " to " + range.getEndStudyDate() + ") to export.",
                "No Data",
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        YearMonth ym = YearMonth.from(range.getStartStudyDate());
        String fileName = "timelog-monthly-" + ym + ".xlsx";
        Path outputFile = storageService.getAppDirectory().resolve(fileName);
        exportService.exportReport(outputFile, allSessions, studyDayService.getPreferences(), range);

        JOptionPane.showMessageDialog(this,
            "Exported report to:\n" + outputFile,
            "Export Complete",
            JOptionPane.INFORMATION_MESSAGE);
    }

    private void exportCustomRangeReport() {
        LocalDate currentStudyToday = studyDayService.getCurrentStudyDate();
        DateRange dr = promptDateRange("Select Export Study Date Range", currentStudyToday.minusDays(7), currentStudyToday);
        if (dr == null) {
            return;
        }

        StudyDayRange range = studyDayService.resolveDateRange("Custom", dr.startDate, dr.endDate);
        List<SessionRecord> allSessions = storageService.loadSessions();
        List<SessionAllocation> allocations = studyDayService.allocateSessions(allSessions, range);

        if (allocations.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                "No sessions found for the selected study date range (" + dr.startDate + " to " + dr.endDate + ") to export.",
                "No Data",
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String fileName = "timelog-custom-" + dr.startDate + "_to_" + dr.endDate + ".xlsx";
        Path outputFile = storageService.getAppDirectory().resolve(fileName);
        exportService.exportReport(outputFile, allSessions, studyDayService.getPreferences(), range);

        JOptionPane.showMessageDialog(this,
            "Exported report to:\n" + outputFile,
            "Export Complete",
            JOptionPane.INFORMATION_MESSAGE);
    }

    private void exportCurrentAnalysisView() {
        List<SessionRecord> rawSessions = storageService.loadSessions();
        
        String period = (String) analysisPeriodCombo.getSelectedItem();
        if (period == null) period = "All Time";
        
        StudyDayRange range = resolveAnalysisRange(period);
        List<SessionAllocation> allocations = studyDayService.allocateSessions(rawSessions, range);

        if (allocations.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                "No sessions found for the current period (" + period + ") to export.",
                "No Data",
                JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String safePeriod = period.replace(":", "").replace(" ", "_");
        String fileName = "timelog-analysis-" + safePeriod + ".xlsx";
        Path outputFile = storageService.getAppDirectory().resolve(fileName);
        exportService.exportReport(outputFile, rawSessions, studyDayService.getPreferences(), range);

        JOptionPane.showMessageDialog(this,
            "Exported report to:\n" + outputFile,
            "Export Complete",
            JOptionPane.INFORMATION_MESSAGE);
    }

    private static class DateRange {
        LocalDate startDate;
        LocalDate endDate;
    }

    private DateRange promptDateRange(String title, LocalDate defaultStart, LocalDate defaultEnd) {
        JPanel panel = new JPanel(new GridLayout(1, 2, 20, 0));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        java.time.format.DateTimeFormatter dlgFormatter = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);

        JPanel startPanel = new JPanel(new BorderLayout(6, 6));
        startPanel.setOpaque(false);
        JLabel startLabel = new JLabel("Start: " + defaultStart.format(dlgFormatter), SwingConstants.CENTER);
        startLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        startPanel.add(startLabel, BorderLayout.NORTH);
        
        final LocalDate[] selectedStart = {defaultStart};
        final LocalDate[] selectedEnd = {defaultEnd};

        CalendarPanel startCalendar = new CalendarPanel(defaultStart, date -> {
            selectedStart[0] = date;
            startLabel.setText("Start: " + date.format(dlgFormatter));
        });
        startCalendar.setPreferredSize(new Dimension(280, 240));
        startPanel.add(startCalendar, BorderLayout.CENTER);

        JPanel endPanel = new JPanel(new BorderLayout(6, 6));
        endPanel.setOpaque(false);
        JLabel endLabel = new JLabel("End: " + defaultEnd.format(dlgFormatter), SwingConstants.CENTER);
        endLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        endPanel.add(endLabel, BorderLayout.NORTH);

        CalendarPanel endCalendar = new CalendarPanel(defaultEnd, date -> {
            selectedEnd[0] = date;
            endLabel.setText("End: " + date.format(dlgFormatter));
        });
        endCalendar.setPreferredSize(new Dimension(280, 240));
        endPanel.add(endCalendar, BorderLayout.CENTER);

        panel.add(startPanel);
        panel.add(endPanel);

        ThemeManager.applyTheme(panel, ThemeManager.getColors(ThemeManager.loadTheme()));

        int result = JOptionPane.showConfirmDialog(this,
            panel,
            title,
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE);

        if (result == JOptionPane.OK_OPTION) {
            LocalDate startLocal = selectedStart[0];
            LocalDate endLocal = selectedEnd[0];

            if (startLocal.isAfter(endLocal)) {
                JOptionPane.showMessageDialog(this,
                    "Start date cannot be after end date.",
                    "Invalid Range",
                    JOptionPane.WARNING_MESSAGE);
                return null;
            }

            DateRange dr = new DateRange();
            dr.startDate = startLocal;
            dr.endDate = endLocal;
            return dr;
        }
        return null;
    }

    private static class CalendarPanel extends JPanel {
        private LocalDate selectedDate;
        private YearMonth displayedMonth;
        
        private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
        private final JPanel daysGrid = new JPanel(new java.awt.GridLayout(0, 7, 2, 2));
        private final java.util.function.Consumer<LocalDate> onDateSelected;

        public CalendarPanel(LocalDate initialDate, java.util.function.Consumer<LocalDate> onDateSelected) {
            this.selectedDate = initialDate;
            this.displayedMonth = YearMonth.from(initialDate);
            this.onDateSelected = onDateSelected;

            setLayout(new BorderLayout(4, 4));
            
            JPanel header = new JPanel(new BorderLayout());
            header.setOpaque(false);
            
            ModernButton prevBtn = new ModernButton("<");
            prevBtn.setPreferredSize(new Dimension(32, 24));
            prevBtn.setMargin(new Insets(0, 0, 0, 0));
            prevBtn.addActionListener(e -> {
                displayedMonth = displayedMonth.minusMonths(1);
                updateCalendar();
            });

            ModernButton nextBtn = new ModernButton(">");
            nextBtn.setPreferredSize(new Dimension(32, 24));
            nextBtn.setMargin(new Insets(0, 0, 0, 0));
            nextBtn.addActionListener(e -> {
                displayedMonth = displayedMonth.plusMonths(1);
                updateCalendar();
            });

            monthLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
            header.add(prevBtn, BorderLayout.WEST);
            header.add(monthLabel, BorderLayout.CENTER);
            header.add(nextBtn, BorderLayout.EAST);
            add(header, BorderLayout.NORTH);

            daysGrid.setOpaque(false);
            add(daysGrid, BorderLayout.CENTER);
            
            updateCalendar();
        }

        private void updateCalendar() {
            daysGrid.removeAll();
            
            String monthName = displayedMonth.getMonth().name().charAt(0) + displayedMonth.getMonth().name().substring(1).toLowerCase();
            monthLabel.setText(monthName + " " + displayedMonth.getYear());

            String[] headers = {"M", "T", "W", "T", "F", "S", "S"};
            for (String h : headers) {
                JLabel lbl = new JLabel(h, SwingConstants.CENTER);
                lbl.setFont(new Font("SansSerif", Font.BOLD, 11));
                daysGrid.add(lbl);
            }

            LocalDate firstOfMonth = displayedMonth.atDay(1);
            int dayOfWeek = firstOfMonth.getDayOfWeek().getValue();
            
            for (int i = 1; i < dayOfWeek; i++) {
                daysGrid.add(new JLabel(""));
            }

            int daysInMonth = displayedMonth.lengthOfMonth();
            ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
            
            for (int day = 1; day <= daysInMonth; day++) {
                LocalDate date = displayedMonth.atDay(day);
                
                ModernButton dayBtn = new ModernButton(String.valueOf(day));
                dayBtn.setPreferredSize(new Dimension(32, 26));
                dayBtn.setMargin(new Insets(0, 0, 0, 0));
                dayBtn.setFont(new Font("SansSerif", Font.PLAIN, 11));
                dayBtn.putClientProperty("themeOverride", true);
                
                if (date.equals(selectedDate)) {
                    dayBtn.setBackground(colors.accent);
                    dayBtn.setForeground(java.awt.Color.WHITE);
                    dayBtn.setBorderColor(colors.accent);
                } else {
                    dayBtn.setBackground(colors.cardBg);
                    dayBtn.setForeground(colors.text);
                    dayBtn.setBorderColor(colors.border);
                }

                dayBtn.addActionListener(e -> {
                    selectedDate = date;
                    updateCalendar();
                    if (onDateSelected != null) {
                        onDateSelected.accept(date);
                    }
                });
                
                daysGrid.add(dayBtn);
            }

            daysGrid.revalidate();
            daysGrid.repaint();
        }
    }

    private void updateTimerButtons() {
        timerStartButton.setEnabled(!timerRunning);
        timerPauseResumeButton.setEnabled(timerStarted);
        timerPauseResumeButton.setText(timerRunning ? "Pause" : "Resume");
        timerStopButton.setEnabled(timerStarted);
        timerResetButton.setEnabled(timerStarted);
    }

    private String formatDuration(long totalSeconds) {
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, seconds);
    }

    private String formatAvgQTime(double avgSec) {
        if (avgSec >= 60) {
            long mins = (long) avgSec / 60;
            long secs = (long) Math.round(avgSec % 60);
            if (secs == 60) {
                mins++;
                secs = 0;
            }
            return mins + "m:" + secs + "s/q";
        } else if (avgSec >= 1.0) {
            return Math.round(avgSec) + "s/q";
        } else {
            return String.format("%.1fs/q", avgSec);
        }
    }

    // MiniWindow launch methods removed (mini mode discarded)

    public String getStopwatchSubject() {
        return stopwatchSubject != null ? stopwatchSubject : (String) stopwatchSubjectCombo.getSelectedItem();
    }

    public boolean isStopwatchStarted() {
        return stopwatchStarted;
    }

    public boolean isStopwatchRunning() {
        return stopwatchRunning;
    }

    public String getTimerSubject() {
        String subject = (String) timerSubjectCombo.getSelectedItem();
        return (subject != null && !subject.isBlank()) ? subject : "General";
    }

    public boolean isTimerStarted() {
        return timerStarted;
    }

    public boolean isTimerRunning() {
        return timerRunning;
    }

    public void showShortcutsHelp() {
        String msg = "Time Logger Keyboard Shortcuts\n\n" +
            "=== Main Window Shortcuts (Alt + Key) ===\n" +
            "Stopwatch:\n" +
            "  Alt + S : Start Stopwatch\n" +
            "  Alt + P : Pause / Resume Stopwatch\n" +
            "  Alt + L : Stop & Log Stopwatch Session\n" +
            "  Alt + R : Reset Stopwatch\n\n" +
            "Timer:\n" +
            "  Alt + S : Start Timer\n" +
            "  Alt + P : Pause / Resume Timer\n" +
            "  Alt + T : Stop Timer\n" +
            "  Alt + R : Reset Timer";
        
        JOptionPane.showMessageDialog(this,
            msg,
            "Keyboard Shortcuts Help",
            JOptionPane.INFORMATION_MESSAGE);
    }

    public static class GoalStreakStats {
        public int todayMinutes;
        public int dailyGoalMinutes;
        public int currentStreak;
        public int maxStreak;
        public boolean todayGoalMet;
    }

    public GoalStreakStats calculateGoalStreakStats() {
        return calculateGoalStreakStats(studyDayService.getCurrentStudyDate());
    }

    public GoalStreakStats calculateGoalStreakStats(LocalDate upToDate) {
        return calculateGoalStreakStats(upToDate, getSessionsForAnalysis());
    }

    public GoalStreakStats calculateGoalStreakStats(LocalDate upToDate, List<SessionRecord> sessions) {
        GoalStreakStats stats = new GoalStreakStats();
        stats.dailyGoalMinutes = storageService.loadDailyGoalMinutes();
        
        if (sessions == null) {
            sessions = getSessionsForAnalysis();
        }
        
        // Group allocated seconds by logical study date
        java.util.Map<LocalDate, Long> secondsPerDay = studyDayService.aggregateByStudyDay(sessions);
        
        stats.todayMinutes = (int) (secondsPerDay.getOrDefault(upToDate, 0L) / 60);
        stats.todayGoalMet = stats.todayMinutes >= stats.dailyGoalMinutes;
        
        // Helper to check if goal was met on a date
        java.util.function.Predicate<LocalDate> metGoal = date -> {
            long sec = secondsPerDay.getOrDefault(date, 0L);
            return (sec / 60) >= stats.dailyGoalMinutes;
        };
        
        // 1. Calculate Current Streak
        int currentStreak = 0;
        if (metGoal.test(upToDate)) {
            LocalDate d = upToDate;
            while (metGoal.test(d)) {
                currentStreak++;
                d = d.minusDays(1);
            }
        } else if (metGoal.test(upToDate.minusDays(1))) {
            LocalDate d = upToDate.minusDays(1);
            while (metGoal.test(d)) {
                currentStreak++;
                d = d.minusDays(1);
            }
        }
        stats.currentStreak = currentStreak;
        
        // 2. Calculate Max Streak
        if (secondsPerDay.isEmpty()) {
            stats.maxStreak = 0;
            return stats;
        }
        
        LocalDate earliest = secondsPerDay.keySet().stream()
            .min(LocalDate::compareTo)
            .orElse(upToDate);
            
        int maxStreak = 0;
        int running = 0;
        LocalDate d = earliest;
        while (!d.isAfter(upToDate)) {
            if (metGoal.test(d)) {
                running++;
                maxStreak = Math.max(maxStreak, running);
            } else {
                running = 0;
            }
            d = d.plusDays(1);
        }
        stats.maxStreak = maxStreak;
        
        return stats;
    }

    private void promptSetDailyGoal() {
        int currentGoal = storageService.loadDailyGoalMinutes();
        int currentHours = currentGoal / 60;
        int currentMins = currentGoal % 60;
        
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 6));
        JSpinner hrSpinner = new JSpinner(new SpinnerNumberModel(currentHours, 0, 24, 1));
        JSpinner minSpinner = new JSpinner(new SpinnerNumberModel(currentMins, 0, 59, 1));
        
        panel.add(new JLabel("Hours:"));
        panel.add(hrSpinner);
        panel.add(new JLabel("Minutes:"));
        panel.add(minSpinner);
        
        int result = JOptionPane.showConfirmDialog(this,
            panel,
            "Set Daily Goal",
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE);
            
        if (result == JOptionPane.OK_OPTION) {
            int hrs = (Integer) hrSpinner.getValue();
            int mins = (Integer) minSpinner.getValue();
            int totalMins = hrs * 60 + mins;
            if (totalMins <= 0) {
                JOptionPane.showMessageDialog(this,
                    "Goal must be greater than 0 minutes.",
                    "Invalid Goal",
                    JOptionPane.WARNING_MESSAGE);
                return;
            }
            storageService.saveDailyGoalMinutes(totalMins);
            refreshAnalysis();
            JOptionPane.showMessageDialog(this,
                "Daily goal saved successfully!",
                "Goal Saved",
                JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void showStudyDayPreferencesDialog() {
        StudyDayPreferences current = storageService.loadStudyDayPreferences();
        StudyDayPreferencesDialog dialog = new StudyDayPreferencesDialog(this, current);
        dialog.setVisible(true);
        StudyDayPreferences updated = dialog.getResultPreferences();
        if (updated != null) {
            applyStudyDayPreferences(updated);
        }
    }

    private void applyStudyDayPreferences(StudyDayPreferences updated) {
        try {
            storageService.saveStudyDayPreferences(updated);
            studyDayService.setPreferences(updated);
            LocalDate newToday = studyDayService.getCurrentStudyDate();
            lastGoalCheckDate = newToday;
            GoalStreakStats stats = calculateGoalStreakStats(newToday);
            // Avoid retroactive notification spam if today's goal is already met after boundary change
            goalNotificationSentToday = stats.todayGoalMet;
            refreshLogsSubjects();
            refreshAnalysis();
            refreshInsights();
            updateStopwatchSessionDetails();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                "Unable to save Study Day preferences:\n" + ex.getMessage(),
                "Save Error",
                JOptionPane.ERROR_MESSAGE);
        }
    }

    public void maybeShowStudyDayOnboarding() {
        StudyDayPreferences prefs = storageService.loadStudyDayPreferences();
        if (prefs.isOnboardingCompleted()) {
            return;
        }
        String[] options = {
            "Configure my study day",
            "Keep midnight-to-midnight reporting",
            "Skip for now"
        };
        int choice = JOptionPane.showOptionDialog(
            this,
            "<html><body style='width: 380px;'>"
                + "<b>When do you usually go to sleep and wake up?</b><br><br>"
                + "If you study after midnight, Adaptive Study Day can group those sessions with the day you started studying "
                + "instead of splitting them at 12:00 AM."
                + "</body></html>",
            "Adaptive Study Day",
            JOptionPane.DEFAULT_OPTION,
            JOptionPane.QUESTION_MESSAGE,
            null,
            options,
            options[0]
        );

        if (choice == 0) {
            StudyDayPreferencesDialog dlg = new StudyDayPreferencesDialog(
                this,
                new StudyDayPreferences(
                    StudyDayPreferences.CURRENT_VERSION,
                    StudyDayMode.ADAPTIVE,
                    prefs.getBedtime(),
                    prefs.getWakeTime(),
                    prefs.getCustomBoundary(),
                    true
                )
            );
            dlg.setVisible(true);
            StudyDayPreferences updated = dlg.getResultPreferences();
            if (updated != null) {
                applyStudyDayPreferences(updated);
            } else {
                storageService.saveStudyDayPreferences(prefs.withOnboardingCompleted(true));
                studyDayService.setPreferences(storageService.loadStudyDayPreferences());
            }
        } else if (choice == 1 || choice == 2 || choice == JOptionPane.CLOSED_OPTION) {
            StudyDayPreferences completed = prefs.withOnboardingCompleted(true);
            storageService.saveStudyDayPreferences(completed);
            studyDayService.setPreferences(completed);
        }
    }

    public void updateTheme(ThemeManager.AppTheme theme) {
        ThemeManager.saveTheme(theme);
        ThemeManager.ThemeColors colors = ThemeManager.getColors(theme);
        ThemeManager.applyTheme(this, colors);
        updateTargetDateCountdown();
        if (aiChatLogPane != null) {
            rebuildChatHtml();
        }
        this.repaint();
    }

    private void updateTargetDateCountdown() {
        LocalDateTime now = LocalDateTime.now();
        // Target date: 6th Feb
        LocalDateTime target2026 = LocalDateTime.of(2026, 2, 6, 0, 0, 0);
        LocalDateTime target2027 = LocalDateTime.of(2027, 2, 6, 0, 0, 0);
        LocalDateTime target = now.isAfter(target2026) ? target2027 : target2026;

        java.time.Duration duration = java.time.Duration.between(now, target);
        long totalSeconds = Math.max(0, duration.getSeconds());

        long days = totalSeconds / 86400;
        long hours = (totalSeconds % 86400) / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        String formattedTarget = target.format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy"));
        String text = String.format("%dd %dh %dm %ds left for %s", days, hours, minutes, seconds, formattedTarget);
        stopwatchTargetCountdownLabel.setText(text);

        ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
        boolean isDark = (ThemeManager.loadTheme() == ThemeManager.AppTheme.DARK 
                       || ThemeManager.loadTheme() == ThemeManager.AppTheme.HIGH_CONTRAST);
        Color iconColor = isDark ? new Color(255, 179, 71) : new Color(210, 105, 30);
        stopwatchTargetCountdownLabel.setIcon(new TargetBullseyeIcon(iconColor));
        stopwatchTargetCountdownLabel.setIconTextGap(6);
        if (isDark) {
            stopwatchTargetCountdownLabel.setForeground(iconColor); // Warm amber/orange
        } else {
            stopwatchTargetCountdownLabel.setForeground(iconColor); // Deep amber/chocolate
        }
    }

    // --- Excel-like Filtering and Sorting helpers ---

    private String getSessionValueForColumn(SessionRecord session, int col, java.time.format.DateTimeFormatter dateFormatter, java.time.format.DateTimeFormatter timeFormatter) {
        switch (col) {
            case 0: {
                LocalDate calDate = session.getStartTime().toLocalDate();
                LocalDate studyDate = studyDayService.getStudyDate(session.getStartTime());
                String dayOfWeekName = calDate.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault());
                String base = calDate.format(dateFormatter) + " (" + dayOfWeekName + ")";
                if (!studyDate.equals(calDate)) {
                    return base + " [Study: " + studyDate.format(dateFormatter) + "]";
                }
                return base;
            }
            case 1: return session.getType().name();
            case 2: return session.getSubject();
            case 3: return session.getDescription();
            case 4: return session.getStartTime().toLocalTime().format(timeFormatter);
            case 5: return session.getEndTime().toLocalTime().format(timeFormatter);
            case 6: return formatDuration(session.getDurationSeconds());
            default: return "";
        }
    }

    private java.util.List<String> getUniqueValuesForColumn(int colIndex) {
        java.time.format.DateTimeFormatter dateFormatter = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM);
        java.time.format.DateTimeFormatter timeFormatter = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.MEDIUM);
        
        List<SessionRecord> rawSessions = storageService.loadSessions();
        return rawSessions.stream()
            .map(s -> getSessionValueForColumn(s, colIndex, dateFormatter, timeFormatter))
            .distinct()
            .sorted(String::compareToIgnoreCase)
            .collect(Collectors.toList());
    }

    private void sortTableColumn(int colIndex, boolean ascending) {
        javax.swing.table.TableRowSorter<?> sorter = (javax.swing.table.TableRowSorter<?>) logsTable.getRowSorter();
        if (sorter != null) {
            java.util.List<javax.swing.RowSorter.SortKey> sortKeys = new java.util.ArrayList<>();
            sortKeys.add(new javax.swing.RowSorter.SortKey(colIndex, ascending ? javax.swing.SortOrder.ASCENDING : javax.swing.SortOrder.DESCENDING));
            sorter.setSortKeys(sortKeys);
            sorter.sort();
        }
    }

    private void showFilterPopup(int colIndex, java.awt.Component invoker, int x, int y) {
        ColumnFilterPopup popup = new ColumnFilterPopup(colIndex);
        popup.show(invoker, x, y);
    }

    private class FilterHeaderRenderer implements javax.swing.table.TableCellRenderer {
        private final javax.swing.table.TableCellRenderer defaultRenderer;

        public FilterHeaderRenderer(javax.swing.table.TableCellRenderer defaultRenderer) {
            this.defaultRenderer = defaultRenderer;
        }

        @Override
        public java.awt.Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            java.awt.Component c = defaultRenderer.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (c instanceof JLabel) {
                JLabel label = (JLabel) c;
                boolean hasActiveFilter = columnFilters.containsKey(column);
                String text = value.toString();
                if (hasActiveFilter) {
                    label.setText(text + " ⛛");
                } else {
                    label.setText(text + " ▾");
                }
            }
            return c;
        }
    }

    private class ColumnFilterPopup extends javax.swing.JPopupMenu {
        private final int colIndex;
        private final JTextField searchField = new JTextField(12);
        private final JPanel listPanel = new JPanel();
        private final JScrollPane scrollPane = new JScrollPane(listPanel);
        private final javax.swing.JCheckBox selectAllBox = new javax.swing.JCheckBox("(Select All)", true);
        private final java.util.List<javax.swing.JCheckBox> valueBoxes = new java.util.ArrayList<>();
        private final java.util.List<String> uniqueValues;
        
        public ColumnFilterPopup(int colIndex) {
            this.colIndex = colIndex;
            this.uniqueValues = getUniqueValuesForColumn(colIndex);
            
            setLayout(new BorderLayout(8, 8));
            setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
            
            // Sort options
            JPanel sortPanel = new JPanel(new java.awt.GridLayout(2, 1, 2, 2));
            sortPanel.setOpaque(false);
            
            JMenuItem sortAsc = new JMenuItem("Sort Ascending (A to Z)");
            sortAsc.addActionListener(e -> {
                sortTableColumn(colIndex, true);
                ColumnFilterPopup.this.setVisible(false);
            });
            JMenuItem sortDesc = new JMenuItem("Sort Descending (Z to A)");
            sortDesc.addActionListener(e -> {
                sortTableColumn(colIndex, false);
                ColumnFilterPopup.this.setVisible(false);
            });
            sortPanel.add(sortAsc);
            sortPanel.add(sortDesc);
            add(sortPanel, BorderLayout.NORTH);
            
            // Search and list container
            JPanel centerPanel = new JPanel(new BorderLayout(4, 4));
            centerPanel.setOpaque(false);
            
            JPanel searchPane = new JPanel(new BorderLayout(4, 4));
            searchPane.setOpaque(false);
            searchPane.add(new JLabel("Search:"), BorderLayout.WEST);
            searchPane.add(searchField, BorderLayout.CENTER);
            centerPanel.add(searchPane, BorderLayout.NORTH);
            
            // Scrollable list
            listPanel.setLayout(new javax.swing.BoxLayout(listPanel, javax.swing.BoxLayout.Y_AXIS));
            listPanel.setOpaque(false);
            
            // Populate valueBoxes
            java.util.Set<String> activeFilter = columnFilters.get(colIndex);
            
            selectAllBox.setOpaque(false);
            selectAllBox.addActionListener(e -> {
                boolean sel = selectAllBox.isSelected();
                for (javax.swing.JCheckBox cb : valueBoxes) {
                    if (cb.isVisible()) {
                        cb.setSelected(sel);
                    }
                }
            });
            listPanel.add(selectAllBox);
            
            for (String val : uniqueValues) {
                boolean isChecked = (activeFilter == null || activeFilter.contains(val));
                javax.swing.JCheckBox cb = new javax.swing.JCheckBox(val.isEmpty() ? "(Blanks)" : val, isChecked);
                cb.setOpaque(false);
                cb.putClientProperty("value", val);
                cb.addActionListener(e -> {
                    boolean allChecked = true;
                    for (javax.swing.JCheckBox b : valueBoxes) {
                        if (!b.isSelected()) {
                            allChecked = false;
                            break;
                        }
                    }
                    selectAllBox.setSelected(allChecked);
                });
                valueBoxes.add(cb);
                listPanel.add(cb);
            }
            
            scrollPane.setPreferredSize(new Dimension(220, 150));
            centerPanel.add(scrollPane, BorderLayout.CENTER);
            add(centerPanel, BorderLayout.CENTER);
            
            // Search field filtering
            searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                private void filterCheckboxes() {
                    String query = searchField.getText().trim().toLowerCase();
                    for (javax.swing.JCheckBox cb : valueBoxes) {
                        String text = cb.getText().toLowerCase();
                        cb.setVisible(text.contains(query));
                    }
                    listPanel.revalidate();
                    listPanel.repaint();
                }
                @Override
                public void insertUpdate(javax.swing.event.DocumentEvent e) { filterCheckboxes(); }
                @Override
                public void removeUpdate(javax.swing.event.DocumentEvent e) { filterCheckboxes(); }
                @Override
                public void changedUpdate(javax.swing.event.DocumentEvent e) { filterCheckboxes(); }
            });
            
            // OK / Cancel Buttons
            JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            btnPanel.setOpaque(false);
            
            ModernButton okBtn = new ModernButton("OK");
            okBtn.addActionListener(e -> {
                java.util.Set<String> selected = new java.util.HashSet<>();
                boolean allSelected = true;
                for (javax.swing.JCheckBox cb : valueBoxes) {
                    if (cb.isSelected()) {
                        selected.add((String) cb.getClientProperty("value"));
                    } else {
                        allSelected = false;
                    }
                }
                
                if (allSelected) {
                    columnFilters.remove(colIndex);
                } else {
                    columnFilters.put(colIndex, selected);
                }
                
                refreshSessionsTable();
                ColumnFilterPopup.this.setVisible(false);
            });
            
            ModernButton cancelBtn = new ModernButton("Cancel");
            cancelBtn.addActionListener(e -> ColumnFilterPopup.this.setVisible(false));
            
            btnPanel.add(okBtn);
            btnPanel.add(cancelBtn);
            add(btnPanel, BorderLayout.SOUTH);
            
            // Apply theme
            ThemeManager.applyTheme(this, ThemeManager.getColors(ThemeManager.loadTheme()));
        }
    }

    // --- System Tray and Notifications ---

    private void initSystemTray() {
        if (!SystemTray.isSupported()) return;
        SystemTray tray = SystemTray.getSystemTray();
        Image image = getIconImage();
        if (image == null) {
            try {
                java.io.InputStream imgStream = AppFrame.class.getResourceAsStream("/com/timelogger/icon.png");
                if (imgStream != null) {
                    image = javax.imageio.ImageIO.read(imgStream);
                }
            } catch (Exception ignored) {}
        }
        if (image != null) {
            trayIcon = new TrayIcon(image, "Time Logger");
            trayIcon.setImageAutoSize(true);
            
            // Double-click to restore
            trayIcon.addActionListener(e -> {
                setVisible(true);
                setExtendedState(JFrame.NORMAL);
                toFront();
            });

            // Build Context Menu
            java.awt.PopupMenu popup = new java.awt.PopupMenu();
            
            java.awt.MenuItem restoreItem = new java.awt.MenuItem("Show Time Logger");
            restoreItem.addActionListener(e -> {
                setVisible(true);
                setExtendedState(JFrame.NORMAL);
                toFront();
            });
            popup.add(restoreItem);
            
            java.awt.MenuItem pauseItem = new java.awt.MenuItem("Pause / Resume Stopwatch");
            pauseItem.addActionListener(e -> {
                if (stopwatchStarted) {
                    togglePauseStopwatch();
                }
            });
            popup.add(pauseItem);

            java.awt.MenuItem stopItem = new java.awt.MenuItem("Stop & Log Stopwatch");
            stopItem.addActionListener(e -> {
                if (stopwatchStarted) {
                    stopAndLogStopwatch();
                }
            });
            popup.add(stopItem);
            
            popup.addSeparator();
            
            java.awt.MenuItem exitItem = new java.awt.MenuItem("Exit");
            exitItem.addActionListener(e -> handleAppExit());
            popup.add(exitItem);
            
            trayIcon.setPopupMenu(popup);
            
            try {
                tray.add(trayIcon);
                trayIconAdded = true;
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public void spawnWindowsNotification(String title, String message, String type) {
        try {
            String appDir = System.getProperty("user.dir");
            java.io.File exeFile = new java.io.File(appDir, "notifier.exe");
            if (!exeFile.exists()) {
                java.io.File jarFile = new java.io.File(AppFrame.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                java.io.File exeInJarDir = new java.io.File(jarFile.getParent(), "notifier.exe");
                if (exeInJarDir.exists()) {
                    exeFile = exeInJarDir;
                }
            }
            if (exeFile.exists()) {
                new ProcessBuilder(exeFile.getAbsolutePath(), title, message, type).start();
            }
        } catch (Exception ignored) {}
    }

    public synchronized void persistCurrentActiveSession() {
        if (!stopwatchStarted && !timerStarted) {
            return;
        }

        if (stopwatchStarted) {
            long elapsed = stopwatchElapsedMillis;
            if (stopwatchRunning) {
                elapsed += (System.nanoTime() - stopwatchStartNano) / 1_000_000;
            }
            long elapsedSec = Math.max(1, elapsed / 1000);
            String activityType = (String) stopwatchActivityTypeCombo.getSelectedItem();
            String activityDetail = "";
            if ("General".equals(activityType)) {
                activityDetail = stopwatchActivityField.getText().trim();
            } else if ("Questions".equals(activityType)) {
                String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
                Object selectedObj = stopwatchQuestionDescCombo.getSelectedItem();
                String qDesc = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : ((String) selectedObj).trim();
                activityDetail = "Questions: " + (qType != null ? qType : "") + (qDesc.isEmpty() ? "" : ", " + qDesc);
            } else if ("Lecture".equals(activityType)) {
                String ch = stopwatchChapterField.getText().trim();
                String lec = stopwatchLectureField.getText().trim();
                activityDetail = "Lecture: Ch " + ch + ", Lec " + lec;
            } else if ("Revision".equals(activityType)) {
                Object selectedObj = stopwatchRevisionTopicCombo.getSelectedItem();
                String topic = (selectedObj == null || "[Add Custom...]".equals(selectedObj)) ? "" : ((String) selectedObj).trim();
                activityDetail = "Revision: " + topic;
            } else if ("Test".equals(activityType)) {
                String testType = (String) stopwatchTestTypeCombo.getSelectedItem();
                String testName = getEffectiveStopwatchTestTopics();
                activityDetail = "Test: " + (testType != null ? testType : "Topic-wise Test") + (testName.isEmpty() ? "" : ", " + testName);
            }

            ActiveSessionState state = new ActiveSessionState(
                ActiveSessionState.SessionMode.STOPWATCH,
                stopwatchSubject != null ? stopwatchSubject : getEffectiveStopwatchSubject(),
                stopwatchSessionStart != null ? stopwatchSessionStart : LocalDateTime.now(),
                elapsedSec,
                currentSessionPauseCount,
                stopwatchRunning,
                activityType,
                activityDetail,
                0,
                0,
                LocalDateTime.now()
            );
            storageService.saveActiveSessionState(state);
        } else if (timerStarted) {
            long elapsedSec = Math.max(1, timerTotalSeconds - timerRemainingSeconds);
            String subject = (String) timerSubjectCombo.getSelectedItem();
            if (subject == null || subject.isBlank()) {
                subject = "General";
            }
            ActiveSessionState state = new ActiveSessionState(
                ActiveSessionState.SessionMode.TIMER,
                subject,
                timerSessionStart != null ? timerSessionStart : LocalDateTime.now(),
                elapsedSec,
                currentSessionPauseCount,
                timerRunning,
                "General",
                "",
                timerTotalSeconds,
                timerRemainingSeconds,
                LocalDateTime.now()
            );
            storageService.saveActiveSessionState(state);
        }
    }

    public void handleAppExit() {
        if (stopwatchStarted || timerStarted) {
            String subjectName = stopwatchStarted ? stopwatchSubject : (String) timerSubjectCombo.getSelectedItem();
            if (subjectName == null || subjectName.isBlank()) subjectName = "General";
            
            long elapsedSec = 0;
            if (stopwatchStarted) {
                long elapsed = stopwatchElapsedMillis;
                if (stopwatchRunning) {
                    elapsed += (System.nanoTime() - stopwatchStartNano) / 1_000_000;
                }
                elapsedSec = elapsed / 1000;
            } else {
                elapsedSec = timerTotalSeconds - timerRemainingSeconds;
            }
            String durationStr = formatDuration(Math.max(0, elapsedSec));

            String message = "A study session is currently in progress (" + subjectName + ", " + durationStr + ").\n"
                    + "Do you really want to close TimeLogger?\n"
                    + "(Your session will be safely preserved for recovery on next launch)";

            int choice = JOptionPane.showConfirmDialog(
                this,
                message,
                "Confirm Exit",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE
            );

            if (choice != JOptionPane.YES_OPTION) {
                return;
            }

            isCleanExitInProgress = true;
            persistCurrentActiveSession();
            spawnWindowsNotification("TimeLogger", "TimeLogger closed. Your active study session was safely preserved.", "info");
        } else {
            int choice = JOptionPane.showConfirmDialog(
                this,
                "Do you really want to close TimeLogger?",
                "Confirm Exit",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
            );

            if (choice != JOptionPane.YES_OPTION) {
                return;
            }

            isCleanExitInProgress = true;
        }

        saveChatHistory();
        cleanupSystemTray();
        if (scientificCalculator != null) {
            scientificCalculator.dispose();
        }
        System.exit(0);
    }

    public void checkAndRecoverInterruptedSession() {
        if (!storageService.hasActiveSessionState()) {
            return;
        }

        ActiveSessionState state = storageService.loadActiveSessionState();
        if (state == null) {
            storageService.clearActiveSessionState();
            return;
        }

        long elapsedSec = state.getElapsedSeconds();
        String durationStr = formatDuration(elapsedSec);
        String modeStr = state.getMode() == ActiveSessionState.SessionMode.STOPWATCH ? "Stopwatch" : "Timer";
        String subject = state.getSubject();
        String details = state.getActivityDetail();
        if (details == null || details.isBlank()) details = state.getActivityType();
        String startTimeStr = state.getSessionStart().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        String msg = "<html><body style='width: 320px; font-family: sans-serif;'>"
                + "<h3 style='color: #d9534f; margin-top: 0;'>Interrupted Study Session Detected</h3>"
                + "<p>An active session was detected from a previous run or unexpected closure:</p>"
                + "<table style='margin: 8px 0;'>"
                + "<tr><td><b>Mode:</b></td><td>" + modeStr + "</td></tr>"
                + "<tr><td><b>Subject:</b></td><td>" + subject + "</td></tr>"
                + "<tr><td><b>Duration:</b></td><td>" + durationStr + "</td></tr>"
                + "<tr><td><b>Activity:</b></td><td>" + details + "</td></tr>"
                + "<tr><td><b>Started at:</b></td><td>" + startTimeStr + "</td></tr>"
                + "</table>"
                + "<p>What would you like to do?</p>"
                + "</body></html>";

        Object[] options = {"Resume Session", "Save & Log Now", "Discard"};
        int choice = JOptionPane.showOptionDialog(
            this,
            msg,
            "Study Session Recovery",
            JOptionPane.YES_NO_CANCEL_OPTION,
            JOptionPane.QUESTION_MESSAGE,
            null,
            options,
            options[0]
        );

        if (choice == 0) { // Resume Session
            SessionRecord.SessionType expectedType = state.getMode() == ActiveSessionState.SessionMode.STOPWATCH
                ? SessionRecord.SessionType.STOPWATCH : SessionRecord.SessionType.TIMER;
            SessionRecord existingMatch = storageService.loadSessions().stream()
                .filter(s -> s.getStartTime().equals(state.getSessionStart()) && s.getType() == expectedType)
                .findFirst()
                .orElse(null);
            this.resumedSession = existingMatch;

            LocalDateTime now = LocalDateTime.now();
            LocalDateTime lastHeartbeat = state.getLastHeartbeat();
            java.time.Duration offlineGap = (lastHeartbeat != null && now.isAfter(lastHeartbeat))
                ? java.time.Duration.between(lastHeartbeat, now)
                : java.time.Duration.ZERO;

            if (state.getMode() == ActiveSessionState.SessionMode.STOPWATCH) {
                tabs.setSelectedIndex(tabs.indexOfTab("Stopwatch"));
                stopwatchSubjectCombo.setSelectedItem(state.getSubject());
                stopwatchSubject = state.getSubject();
                stopwatchSubjectLabel.setText("Subject: " + stopwatchSubject);
                stopwatchSessionStart = state.getSessionStart().plus(offlineGap);
                stopwatchElapsedMillis = state.getElapsedSeconds() * 1000;
                stopwatchStarted = true;
                stopwatchRunning = false;
                currentSessionPauseCount = state.getPauseCount();
                stopwatchTimeLabel.setText(durationStr);

                // Restore activity fields
                String detail = state.getActivityDetail();
                if (detail != null && !detail.isBlank()) {
                    applyStopwatchActivityDetail(detail);
                } else if (state.getActivityType() != null && !state.getActivityType().isBlank()) {
                    stopwatchActivityTypeCombo.setSelectedItem(state.getActivityType());
                } else {
                    stopwatchActivityTypeCombo.setSelectedItem("General");
                    stopwatchActivityField.setText("");
                }

                updateStopwatchButtons();
                stopwatchPauseResumeButton.setText("Resume");
                updateStopwatchSessionDetails();
                persistCurrentActiveSession();
            } else {
                tabs.setSelectedIndex(tabs.indexOfTab("Timer"));
                timerSubjectCombo.setSelectedItem(state.getSubject());
                timerSessionStart = state.getSessionStart().plus(offlineGap);
                timerTotalSeconds = state.getTimerTotalSeconds();
                timerRemainingSeconds = state.getTimerRemainingSeconds();
                timerStarted = true;
                timerRunning = false;
                currentSessionPauseCount = state.getPauseCount();
                timerTimeLabel.setText(formatDuration(Math.max(0, timerRemainingSeconds)));
                updateTimerButtons();
                timerPauseResumeButton.setText("Resume");
                updateTimerSessionDetails();
                persistCurrentActiveSession();
            }
        } else if (choice == 1) { // Save & Log Now
            LocalDateTime endTime = state.getLastHeartbeat() != null
                ? state.getLastHeartbeat()
                : state.getSessionStart().plusSeconds(state.getElapsedSeconds());
            SessionRecord record = new SessionRecord(
                state.getMode() == ActiveSessionState.SessionMode.STOPWATCH ? SessionRecord.SessionType.STOPWATCH : SessionRecord.SessionType.TIMER,
                state.getSubject(),
                state.getSessionStart(),
                endTime,
                state.getElapsedSeconds(),
                state.getActivityDetail(),
                state.getPauseCount()
            );
            storageService.appendSession(record);
            storageService.clearActiveSessionState();
            refreshSessionsTable();
            refreshExportAvailability();
            notifySessionLogged(state.getElapsedSeconds());
            JOptionPane.showMessageDialog(this, "Interrupted session saved to logs.", "Session Recovered", JOptionPane.INFORMATION_MESSAGE);
        } else { // Discard or closed
            storageService.clearActiveSessionState();
        }
    }

    public void cleanupSystemTray() {
        if (SystemTray.isSupported() && trayIcon != null && trayIconAdded) {
            try {
                SystemTray.getSystemTray().remove(trayIcon);
                trayIconAdded = false;
            } catch (Exception ignored) {}
        }
    }

    public void restoreFromTray() {
        setVisible(true);
        setExtendedState(JFrame.NORMAL);
        toFront();
        requestFocus();
    }

    private void sendNotification(String title, String message, TrayIcon.MessageType type) {
        if (trayIcon != null && storageService.loadNotificationEnabled()) {
            trayIcon.displayMessage(title, message, type);
        }
    }

    private void notifySessionLogged(long durationSeconds) {
        if (durationSeconds <= 0 || !storageService.loadNotificationEnabled()) return;

        long mins = durationSeconds / 60;
        String durationStr = mins + " minutes";
        if (mins >= 60) {
            durationStr = (mins / 60) + " hr " + (mins % 60) + " mins";
        }

        String advice = "Take a 5-minute break to refresh your mind!";
        if (durationSeconds >= 3600) {
            advice = "Take a 15-minute break. Walk around and hydrate!";
        } else if (durationSeconds >= 1800) {
            advice = "Take a 10-minute break. Rest your eyes!";
        }

        sendNotification("Session Logged!", "Tracked " + durationStr + ". " + advice, TrayIcon.MessageType.INFO);
    }

    // --- Insights UI Panel ---

    private javax.swing.JComponent createInsightsPanel() {
        JPanel mainPanel = new JPanel(new BorderLayout(12, 12));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        // Top Row: Summary Cards (Burnout Risk & Productivity Index)
        JPanel topRow = new JPanel(new GridLayout(1, 2, 12, 12));
        
        JPanel riskCard = new JPanel(new BorderLayout(8, 8));
        riskCard.setName("summaryPanel");
        riskCard.setBorder(BorderFactory.createTitledBorder("Burnout Risk Meter"));
        burnoutRiskLabel.setFont(new Font("SansSerif", Font.BOLD, 48));
        burnoutStatusLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        riskCard.add(burnoutRiskLabel, BorderLayout.CENTER);
        riskCard.add(burnoutStatusLabel, BorderLayout.SOUTH);
        topRow.add(riskCard);

        JPanel prodCard = new JPanel(new BorderLayout(8, 8));
        prodCard.setName("summaryPanel");
        prodCard.setBorder(BorderFactory.createTitledBorder("Productivity Index"));
        productivityIndexLabel.setFont(new Font("SansSerif", Font.BOLD, 48));
        productivityProgress.setStringPainted(true);
        prodCard.add(productivityIndexLabel, BorderLayout.CENTER);
        prodCard.add(productivityProgress, BorderLayout.SOUTH);
        topRow.add(prodCard);

        mainPanel.add(topRow, BorderLayout.NORTH);

        // Middle Panel: Bento Split (Warnings & Details)
        JPanel middleRow = new JPanel(new GridLayout(1, 2, 12, 12));

        JPanel warningCard = new JPanel(new BorderLayout(8, 8));
        warningCard.setName("summaryPanel");
        warningCard.setBorder(BorderFactory.createTitledBorder("Warning Signs & Advice"));
        warningsContainer.setLayout(new javax.swing.BoxLayout(warningsContainer, javax.swing.BoxLayout.Y_AXIS));
        warningsContainer.setOpaque(false);
        warningCard.add(new JScrollPane(warningsContainer), BorderLayout.CENTER);
        middleRow.add(warningCard);

        JPanel detailsCard = new JPanel(new GridBagLayout());
        detailsCard.setName("summaryPanel");
        detailsCard.setBorder(BorderFactory.createTitledBorder("7-Day Analytics Details"));
        
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        addDetailRow(detailsCard, "Total Hours Tracked:", insightDetailHours, gbc, 0);
        addDetailRow(detailsCard, "Consecutive Active Days:", insightDetailDays, gbc, 1);
        addDetailRow(detailsCard, "Late-Night Sessions:", insightDetailLateNights, gbc, 2);
        addDetailRow(detailsCard, "Average Break Ratio:", insightDetailBreakRatio, gbc, 3);
        addDetailRow(detailsCard, "Total Mid-Session Breaks:", insightDetailMidSessionBreaks, gbc, 4);
        addDetailRow(detailsCard, "Study Session Efficiency:", insightDetailEfficiency, gbc, 5);
        addDetailRow(detailsCard, "Avg Attention Span:", insightDetailAttentionSpan, gbc, 6);
        addDetailRow(detailsCard, "Cognitive Focus Score:", insightDetailFocusScore, gbc, 7);
        addDetailRow(detailsCard, "7-Day Accumulated XP:", insightDetailTotalXp, gbc, 8);
        addDetailRow(detailsCard, "Average XP / Active Day:", insightDetailAvgXp, gbc, 9);
        
        middleRow.add(detailsCard);

        mainPanel.add(middleRow, BorderLayout.CENTER);

        // Bottom Panel: Preferences
        JPanel prefsCard = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 8));
        prefsCard.setName("summaryPanel");
        prefsCard.setBorder(BorderFactory.createTitledBorder("Windows Notification Settings"));
        
        enableNotificationsCheckbox = new javax.swing.JCheckBox("Enable Windows Notifications");
        enableNotificationsCheckbox.setSelected(storageService.loadNotificationEnabled());
        enableNotificationsCheckbox.setOpaque(false);
        enableNotificationsCheckbox.addActionListener(e -> storageService.saveNotificationEnabled(enableNotificationsCheckbox.isSelected()));

        enableBreakRemindersCheckbox = new javax.swing.JCheckBox("Enable 50-Min Break Reminders");
        enableBreakRemindersCheckbox.setSelected(storageService.loadBreakRemindersEnabled());
        enableBreakRemindersCheckbox.setOpaque(false);
        enableBreakRemindersCheckbox.addActionListener(e -> storageService.saveBreakRemindersEnabled(enableBreakRemindersCheckbox.isSelected()));

        prefsCard.add(enableNotificationsCheckbox);
        prefsCard.add(enableBreakRemindersCheckbox);

        mainPanel.add(prefsCard, BorderLayout.SOUTH);

        // Wrap in a viewport scrollpane
        JScrollPane scrollPane = new JScrollPane(mainPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        return scrollPane;
    }

    private void addDetailRow(JPanel panel, String labelText, JLabel valueLabel, GridBagConstraints gbc, int row) {
        gbc.gridy = row;
        gbc.gridx = 0;
        gbc.weightx = 0.6;
        JLabel lbl = new JLabel(labelText);
        lbl.setFont(new Font("SansSerif", Font.PLAIN, 12));
        panel.add(lbl, gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.4;
        valueLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        panel.add(valueLabel, gbc);
    }

    private void refreshInsights() {
        List<SessionRecord> allSessions = getSessionsForAnalysis();
        LocalDate today = studyDayService.getCurrentStudyDate();
        StudyDayRange last7Range = studyDayService.resolvePeriod("Last 7 Days");
        List<SessionAllocation> recentAllocations = studyDayService.allocateSessions(allSessions, last7Range);
        List<SessionRecord> recentSessions = recentAllocations.stream()
            .filter(SessionAllocation::isAttributesDiscreteMetrics)
            .map(SessionAllocation::getOriginalSession)
            .collect(Collectors.toList());

        // 1. Total Hours Tracked
        double totalHours = recentAllocations.stream()
            .mapToLong(SessionAllocation::getAllocatedActiveSeconds)
            .sum() / 3600.0;

        // 2. Active Days Count
        java.util.Set<LocalDate> activeDates = recentAllocations.stream()
            .filter(a -> a.getAllocatedActiveSeconds() > 0)
            .map(SessionAllocation::getStudyDate)
            .collect(Collectors.toSet());
        int activeDaysCount = activeDates.size();

        // 3. Consecutive Active Days
        int consecutiveActiveDays = 0;
        LocalDate checkDate = today;
        // If today has no sessions, check starting from yesterday
        if (!activeDates.contains(today)) {
            checkDate = today.minusDays(1);
        }
        while (activeDates.contains(checkDate)) {
            consecutiveActiveDays++;
            checkDate = checkDate.minusDays(1);
        }

        // 4. Late-Night Sessions
        int lateNightSessions = 0;
        for (SessionRecord s : recentSessions) {
            int startHour = s.getStartTime().getHour();
            int endHour = s.getEndTime().getHour();
            if (startHour >= 23 || startHour < 5 || endHour >= 23 || endHour < 5) {
                lateNightSessions++;
            }
        }

        // 5. Average Break Ratio
        double totalBreakRatioSum = 0;
        int activeDaysWithSessions = 0;
        
        java.util.Map<LocalDate, List<SessionAllocation>> allocsByDate = recentAllocations.stream()
            .collect(Collectors.groupingBy(SessionAllocation::getStudyDate));

        for (java.util.Map.Entry<LocalDate, List<SessionAllocation>> entry : allocsByDate.entrySet()) {
            List<SessionAllocation> dailyAllocs = new ArrayList<>(entry.getValue());
            dailyAllocs.sort(java.util.Comparator.comparing(SessionAllocation::getIntervalStart));
            
            long activeSeconds = dailyAllocs.stream().mapToLong(SessionAllocation::getAllocatedActiveSeconds).sum();
            long breakSeconds = 0;
            for (int i = 0; i < dailyAllocs.size() - 1; i++) {
                LocalDateTime endPrev = dailyAllocs.get(i).getIntervalEnd();
                LocalDateTime startNext = dailyAllocs.get(i + 1).getIntervalStart();
                long gap = java.time.Duration.between(endPrev, startNext).toSeconds();
                if (gap > 0) {
                    breakSeconds += gap;
                }
            }
            if (activeSeconds > 0) {
                totalBreakRatioSum += (double) breakSeconds / activeSeconds;
                activeDaysWithSessions++;
            }
        }

        double avgBreakRatio = activeDaysWithSessions > 0 ? (totalBreakRatioSum / activeDaysWithSessions) : 1.0;

        // Calculate Burnout Risk Score
        double burnoutScore = 0;
        burnoutScore += totalHours * 1.5; // 66 hours = 100%
        if (activeDaysCount > 0 && avgBreakRatio < 0.15) {
            burnoutScore += 20.0;
        }
        int riskPercent = (int) Math.max(0, Math.min(100, burnoutScore));

        // Update Burnout UI
        burnoutRiskLabel.setText(riskPercent + "%");
        ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
        if (riskPercent >= 70) {
            burnoutRiskLabel.setForeground(java.awt.Color.RED);
            burnoutStatusLabel.setText("High Burnout Risk! Rest is required.");
            burnoutStatusLabel.setForeground(java.awt.Color.RED);
        } else if (riskPercent >= 30) {
            burnoutRiskLabel.setForeground(java.awt.Color.ORANGE);
            burnoutStatusLabel.setText("Moderate Burnout Risk. Schedule breaks.");
            burnoutStatusLabel.setForeground(java.awt.Color.ORANGE);
        } else {
            burnoutRiskLabel.setForeground(colors.accent);
            burnoutStatusLabel.setText("Low Burnout Risk. Doing great!");
            burnoutStatusLabel.setForeground(colors.text);
        }

        // Calculate Productivity Index
        double dailyGoalHrs = storageService.loadDailyGoalMinutes() / 60.0;
        double targetHours = dailyGoalHrs * 7.0;
        double goalAchievementRate = targetHours > 0 ? Math.min(1.0, totalHours / targetHours) : 1.0;
        double pacingFactor = 1.0 - (riskPercent / 200.0);
        int prodIndex = (int) (goalAchievementRate * pacingFactor * 100.0);

        // Update Productivity UI
        productivityIndexLabel.setText(prodIndex + "/100");
        productivityProgress.setValue(prodIndex);

        // Calculate mid-session breaks & efficiency for the last 7 days
        long totalSpanSeconds = 0;
        long totalActiveSeconds = 0;
        for (SessionAllocation alloc : recentAllocations) {
            long span = java.time.Duration.between(alloc.getIntervalStart(), alloc.getIntervalEnd()).toSeconds();
            totalSpanSeconds += Math.max(0L, span);
            totalActiveSeconds += alloc.getAllocatedActiveSeconds();
        }
        long totalMidSessionBreaks = Math.max(0, totalSpanSeconds - totalActiveSeconds);
        double efficiencyVal = totalSpanSeconds > 0 ? ((double) totalActiveSeconds / totalSpanSeconds) * 100.0 : 100.0;

        // Attention span & focus score calculation
        double avgAttentionSpanMin = 0;
        double avgFocusScore = 0;
        double avgAttentionSpanRatio = 1.0;
        if (!recentSessions.isEmpty()) {
            avgFocusScore = recentSessions.stream().mapToInt(this::calculateSessionFocusScore).average().orElse(0.0);
            avgAttentionSpanMin = recentSessions.stream().mapToDouble(s -> {
                long activeSec = s.getDurationSeconds();
                int pauses = getSessionPauseCount(s);
                double avgBlockMin = (activeSec / (double) (pauses + 1)) / 60.0;
                double[] targets = getSessionOptimalMinTargets(s);
                double minTarget = targets[0];
                return avgBlockMin * (35.0 / minTarget);
            }).average().orElse(0.0);
            avgAttentionSpanRatio = recentSessions.stream().mapToDouble(s -> {
                long activeSec = s.getDurationSeconds();
                int pauses = getSessionPauseCount(s);
                double avgBlockMin = (activeSec / (double) (pauses + 1)) / 60.0;
                double[] targets = getSessionOptimalMinTargets(s);
                return Math.min(1.0, avgBlockMin / targets[0]);
            }).average().orElse(1.0);
        }

        // Format focus score text with classification
        String focusText = "-";
        if (!recentSessions.isEmpty()) {
            String focusLevel = "Fragmented";
            if (avgFocusScore >= 85) focusLevel = "Deep Focus";
            else if (avgFocusScore >= 70) focusLevel = "Good Focus";
            else if (avgFocusScore >= 50) focusLevel = "Moderate Focus";
            focusText = String.format("%d/100 (%s)", (int) avgFocusScore, focusLevel);
        }

        // Update Metrics Labels
        insightDetailHours.setText(String.format("%.1f hrs", totalHours));
        insightDetailDays.setText(consecutiveActiveDays + " days");
        insightDetailLateNights.setText(lateNightSessions + " sessions");
        insightDetailBreakRatio.setText(String.format("%.1f%%", avgBreakRatio * 100));
        insightDetailMidSessionBreaks.setText(formatDuration(totalMidSessionBreaks));
        insightDetailEfficiency.setText(String.format("%.1f%%", efficiencyVal));
        insightDetailAttentionSpan.setText(!recentSessions.isEmpty() ? String.format("%.1f mins", avgAttentionSpanMin) : "-");
        insightDetailFocusScore.setText(focusText);

        // Calculate XP metrics for the last 7 days
        int recentXpGained = (int) Math.round(totalActiveSeconds / 60.0);
        int recentXpDeducted = (int) Math.round(totalMidSessionBreaks / 60.0 * 0.25);
        int recentNetXp = recentXpGained - recentXpDeducted;
        double avgRecentXpPerDay = activeDaysCount > 0 ? (double) recentNetXp / activeDaysCount : 0.0;

        insightDetailTotalXp.setText(recentNetXp + " XP");
        insightDetailAvgXp.setText(String.format("%.1f XP/day", avgRecentXpPerDay));

        // Update Warnings & Recommendations
        warningsContainer.removeAll();
        boolean hasMessages = false;

        if (totalHours > 56.0) {
            addWarningLabel("⚠️ Extreme Load: Tracked over 56 hours. High fatigue risk.");
            hasMessages = true;
        }
        if (activeDaysCount > 0 && avgBreakRatio < 0.15) {
            addWarningLabel("⚠️ Insufficient Breaks: Break ratio is under 15%. Rest more.");
            hasMessages = true;
        }
        if (!recentSessions.isEmpty()) {
            if (avgAttentionSpanMin < 25.0 && avgAttentionSpanRatio < 0.8) {
                addTipLabel("💡 Focus Tip: Study blocks are shorter than recommended for these activities. Try to minimize interruptions.");
                hasMessages = true;
            } else if (avgAttentionSpanMin > 120.0) {
                addTipLabel("💡 Focus Tip: Very long focus blocks (> 2 hrs). Remember to take a rest every hour.");
                hasMessages = true;
            }
            if (avgFocusScore < 60.0) {
                addTipLabel("💡 Focus Tip: Fragmented study. Remove phone/tab distractions to stay in the zone.");
                hasMessages = true;
            }
            double breakLossPct = recentXpGained > 0 ? ((double) recentXpDeducted / recentXpGained) * 100.0 : 0.0;
            if (breakLossPct > 20.0) {
                addTipLabel(String.format("💡 XP Tip: High break deductions (%.1f%% of XP lost). Try to minimize pauses during active study blocks.", breakLossPct));
                hasMessages = true;
            }
        }
        if (!hasMessages) {
            JLabel okayLabel = new JLabel("✓ Your tracking habits look balanced and healthy!");
            okayLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
            okayLabel.setForeground(colors.accent);
            warningsContainer.add(okayLabel);
        }

        warningsContainer.revalidate();
        warningsContainer.repaint();
    }

    private void addWarningLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 12));
        lbl.setForeground(java.awt.Color.RED);
        lbl.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        warningsContainer.add(lbl);
    }

    private void addTipLabel(String text) {
        JLabel lbl = new JLabel(text);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 12));
        ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
        lbl.setForeground(colors.accent);
        lbl.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        warningsContainer.add(lbl);
    }

    private int getSessionPauseCount(SessionRecord s) {
        if (s.getPauseCount() > 0) {
            return s.getPauseCount();
        }
        long span = java.time.Duration.between(s.getStartTime(), s.getEndTime()).toSeconds();
        long active = s.getDurationSeconds();
        long breakSec = Math.max(0, span - active);
        if (breakSec == 0) {
            return 0;
        }
        return (int) Math.max(1, breakSec / 300);
    }

    private double[] getSessionOptimalMinTargets(SessionRecord s) {
        String desc = s.getDescription() != null ? s.getDescription() : "";
        double minTarget = 25.0;
        double maxTarget = 120.0;
        
        if (desc.startsWith("Lecture: ")) {
            minTarget = 45.0;
            maxTarget = 150.0;
        } else if (desc.startsWith("Revision: ")) {
            minTarget = 20.0;
            maxTarget = 50.0;
        } else if (desc.startsWith("Questions: ")) {
            String lower = desc.toLowerCase();
            if (lower.contains("dpp") || lower.contains("daily practice") || lower.contains("solved: 1") || lower.contains("solved: 2") || lower.contains("solved: 3") || lower.contains("solved: 4") || lower.contains("solved: 5") || lower.contains("solved: 6") || lower.contains("solved: 7") || lower.contains("solved: 8") || lower.contains("solved: 9") || (lower.contains("solved: 1") && !lower.contains("solved: 16") && !lower.contains("solved: 17") && !lower.contains("solved: 18") && !lower.contains("solved: 19"))) {
                // DPP / short question sessions (11-15 questions, ~15-20 min)
                minTarget = 15.0;
                maxTarget = 40.0;
            } else {
                // Practice / PYQ sessions (20-30 questions, ~40-50 min)
                minTarget = 25.0;
                maxTarget = 75.0;
            }
        }
        return new double[]{minTarget, maxTarget};
    }

    private int calculateSessionFocusScore(SessionRecord s) {
        long activeSec = s.getDurationSeconds();
        if (activeSec < 60) return 100; // Ignore tiny sessions under a minute
        
        double[] targets = getSessionOptimalMinTargets(s);
        double minTarget = targets[0];
        double maxTarget = targets[1];
        
        int pauses = getSessionPauseCount(s);
        double avgBlockMin = (activeSec / (double) (pauses + 1)) / 60.0;
        
        double blockScore;
        if (avgBlockMin >= minTarget && avgBlockMin <= maxTarget) {
            blockScore = 100;
        } else if (avgBlockMin < minTarget) {
            blockScore = Math.max(20, 100 - (minTarget - avgBlockMin) * (80.0 / minTarget));
        } else {
            blockScore = Math.max(50, 100 - (avgBlockMin - maxTarget) * 0.5);
        }
        
        long spanSec = java.time.Duration.between(s.getStartTime(), s.getEndTime()).toSeconds();
        double efficiency = spanSec > 0 ? ((double) activeSec / spanSec) * 100.0 : 100.0;
        
        double efficiencyScore;
        if (efficiency >= 80) {
            efficiencyScore = 100;
        } else {
            efficiencyScore = Math.max(20, 100 - (80 - efficiency) * 1.5);
        }
        
        double score = (blockScore * 0.6) + (efficiencyScore * 0.4);
        return (int) Math.max(0, Math.min(100, score));
    }

    private long lastGoalCheckMillis = 0;

    private void checkGoalAchievement(long activeSeconds) {
        LocalDate today = studyDayService.getCurrentStudyDate();
        if (!today.equals(lastGoalCheckDate)) {
            goalNotificationSentToday = false;
            lastGoalCheckDate = today;
        }

        if (goalNotificationSentToday) return;

        long nowMillis = System.currentTimeMillis();
        if (activeSeconds > 0 && (nowMillis - lastGoalCheckMillis) < 1000) {
            return;
        }
        lastGoalCheckMillis = nowMillis;

        // calculateGoalStreakStats() already includes the live active stopwatch/timer session via getSessionsForAnalysis()
        GoalStreakStats stats = calculateGoalStreakStats();
        if (stats.dailyGoalMinutes <= 0) return;

        if (stats.todayMinutes >= stats.dailyGoalMinutes) {
            sendNotification("Goal Achieved! 🎉", 
                "You have met your daily goal of " + stats.dailyGoalMinutes + " minutes today!", 
                TrayIcon.MessageType.INFO);
            goalNotificationSentToday = true;
        }
    }

    private static class WeeklyBarChartPanel extends JPanel {
        private java.util.Map<java.time.DayOfWeek, Long> data = new java.util.HashMap<>();

        public WeeklyBarChartPanel() {
            setOpaque(false);
            setPreferredSize(new Dimension(200, 140));
        }

        public void setData(java.util.Map<java.time.DayOfWeek, Long> data) {
            this.data = data != null ? data : new java.util.HashMap<>();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
            int w = getWidth();
            int h = getHeight();

            int paddingLeft = 16;
            int paddingRight = 16;
            int paddingTop = 20;
            int paddingBottom = 24;

            int chartW = w - paddingLeft - paddingRight;
            int chartH = h - paddingTop - paddingBottom;

            long maxVal = 0;
            for (long val : data.values()) {
                if (val > maxVal) maxVal = val;
            }
            if (maxVal == 0) maxVal = 3600;

            DayOfWeek[] days = DayOfWeek.values();
            int barGap = 6;
            int numBars = days.length;
            int barW = (chartW - (barGap * (numBars - 1))) / numBars;

            g2.setColor(colors.border);
            g2.drawLine(paddingLeft, h - paddingBottom, w - paddingRight, h - paddingBottom);

            String[] dayLabels = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

            for (int i = 0; i < numBars; i++) {
                DayOfWeek day = days[i];
                long seconds = data.getOrDefault(day, 0L);
                double ratio = (double) seconds / maxVal;
                int barH = (int) (ratio * chartH);

                int x = paddingLeft + i * (barW + barGap);
                int y = h - paddingBottom - barH;

                if (seconds > 0) {
                    GradientPaint gp = new GradientPaint(x, y, colors.accent, x, y + barH, new Color(colors.accent.getRed(), colors.accent.getGreen(), colors.accent.getBlue(), 50));
                    g2.setPaint(gp);
                    g2.fillRoundRect(x, y, barW, barH, 4, 4);
                }

                g2.setColor(colors.text);
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                FontMetrics fm = g2.getFontMetrics();
                String lbl = dayLabels[i];
                int lblX = x + (barW - fm.stringWidth(lbl)) / 2;
                int lblY = h - paddingBottom + 14;
                g2.drawString(lbl, lblX, lblY);

                if (seconds > 0) {
                    double hrs = seconds / 3600.0;
                    String hrsStr = String.format("%.1fh", hrs);
                    g2.setFont(new Font("SansSerif", Font.BOLD, 9));
                    FontMetrics fmHrs = g2.getFontMetrics();
                    int hrsX = x + (barW - fmHrs.stringWidth(hrsStr)) / 2;
                    int hrsY = y - 4;
                    g2.drawString(hrsStr, hrsX, hrsY);
                }
            }
            g2.dispose();
        }
    }

    private static class DailyTimelinePanel extends JPanel {
        private List<SessionAllocation> allocations = new ArrayList<>();
        private boolean isAverageMode = false;
        private long daysInPeriod = 1;
        private LocalDate targetDate;
        private java.time.LocalTime boundary = java.time.LocalTime.MIDNIGHT;

        public DailyTimelinePanel() {
            setOpaque(false);
            setPreferredSize(new Dimension(600, 70));
            setToolTipText("");
        }

        public void setSingleDayData(List<SessionRecord> allSessions, LocalDate targetDate, java.time.LocalTime boundary) {
            this.isAverageMode = false;
            this.daysInPeriod = 1;
            this.targetDate = targetDate;
            this.boundary = boundary != null ? boundary : java.time.LocalTime.MIDNIGHT;
            List<SessionAllocation> dayAllocs = new ArrayList<>();
            for (SessionRecord s : allSessions) {
                for (SessionAllocation a : StudyDayService.allocateSession(s, this.boundary)) {
                    if (a.getStudyDate().equals(targetDate)) {
                        dayAllocs.add(a);
                    }
                }
            }
            dayAllocs.sort(java.util.Comparator.comparing(SessionAllocation::getIntervalStart));
            this.allocations = dayAllocs;
            repaint();
        }

        public void setAverageData(List<SessionAllocation> filteredAllocations, long daysInPeriod, java.time.LocalTime boundary) {
            this.isAverageMode = true;
            this.daysInPeriod = Math.max(1, daysInPeriod);
            this.targetDate = null;
            this.boundary = boundary != null ? boundary : java.time.LocalTime.MIDNIGHT;
            this.allocations = new ArrayList<>(filteredAllocations);
            repaint();
        }

        private int countDaysActiveAt(int offsetFromBoundaryMin) {
            int boundaryMin = StudyDayService.toMinutes(boundary);
            java.util.Set<LocalDate> activeDates = new java.util.HashSet<>();
            for (SessionAllocation alloc : allocations) {
                LocalDate date = alloc.getStudyDate();
                LocalDateTime dayStart = StudyDayService.getDayStart(date, boundary);
                long startOffset = java.time.Duration.between(dayStart, alloc.getIntervalStart()).toMinutes();
                long endOffset = java.time.Duration.between(dayStart, alloc.getIntervalEnd()).toMinutes();
                if (offsetFromBoundaryMin >= startOffset && offsetFromBoundaryMin <= endOffset) {
                    activeDates.add(date);
                }
            }
            return activeDates.size();
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            if (allocations.isEmpty()) {
                return isAverageMode ? "No study sessions logged in this period." : "No sessions tracked on this study day.";
            }

            int w = getWidth();
            int paddingLeft = 20;
            int paddingRight = 20;
            int chartW = w - paddingLeft - paddingRight;

            int mouseX = e.getX();
            if (mouseX < paddingLeft || mouseX > w - paddingRight) return null;

            int boundaryMin = StudyDayService.toMinutes(boundary);

            if (isAverageMode) {
                double ratio = (double) (mouseX - paddingLeft) / chartW;
                int totalMinutes = 24 * 60;
                int offsetMin = (int) (ratio * totalMinutes);
                if (offsetMin < 0) offsetMin = 0;
                if (offsetMin >= totalMinutes) offsetMin = totalMinutes - 1;

                int actualMinOfDay = (boundaryMin + offsetMin) % totalMinutes;
                int hour = actualMinOfDay / 60;
                int minute = actualMinOfDay % 60;
                String timeStr = String.format("%02d:%02d", hour, minute);

                int activeDays = countDaysActiveAt(offsetMin);
                double percentage = (double) activeDays * 100.0 / daysInPeriod;
                return String.format("<html><b>Time of Day:</b> %s<br><b>Study Frequency:</b> %.1f%% (%d / %d days)</html>",
                    timeStr, percentage, activeDays, daysInPeriod);
            } else {
                LocalDateTime timelineStart = StudyDayService.getDayStart(targetDate, boundary);
                LocalDateTime timelineEnd = StudyDayService.getDayEnd(targetDate, boundary);

                long totalTimelineSec = java.time.Duration.between(timelineStart, timelineEnd).toSeconds();
                if (totalTimelineSec <= 0) return null;

                double ratio = (double) (mouseX - paddingLeft) / chartW;
                long offsetSeconds = (long) (ratio * totalTimelineSec);
                LocalDateTime hoverTime = timelineStart.plusSeconds(offsetSeconds);

                for (SessionAllocation alloc : allocations) {
                    if (!hoverTime.isBefore(alloc.getIntervalStart()) && !hoverTime.isAfter(alloc.getIntervalEnd())) {
                        SessionRecord s = alloc.getOriginalSession();
                        long activeSec = alloc.getAllocatedActiveSeconds();
                        long spanSec = java.time.Duration.between(alloc.getIntervalStart(), alloc.getIntervalEnd()).toSeconds();
                        long breakSec = Math.max(0, spanSec - activeSec);
                        double efficiency = spanSec > 0 ? ((double) activeSec / spanSec) * 100.0 : 100.0;

                        String activeStr = String.format("%d min", activeSec / 60);
                        if (activeSec >= 3600) {
                            activeStr = (activeSec / 3600) + "h " + ((activeSec % 3600) / 60) + "m";
                        }

                        String breakStr = "";
                        if (breakSec > 0) {
                            breakStr = String.format("<br>Mid-Session Breaks: %d min (Efficiency: %.1f%%)", breakSec / 60, efficiency);
                        }
                        String estStr = alloc.isEstimated() ? "<br><i>Estimated cross-boundary allocation</i>" : "";

                        return "<html><b>Subject:</b> " + s.getSubject() +
                               "<br><b>Activity:</b> " + s.getDescription() +
                               "<br><b>Slice:</b> " + alloc.getIntervalStart().toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + 
                               " - " + alloc.getIntervalEnd().toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) +
                               "<br><b>Allocated Active:</b> " + activeStr +
                               breakStr + estStr + "</html>";
                    }
                }

                return "Idle/Break between sessions";
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
            int w = getWidth();
            int h = getHeight();

            int paddingLeft = 20;
            int paddingRight = 20;
            int paddingTop = 10;
            int paddingBottom = 30;

            int chartW = w - paddingLeft - paddingRight;
            int barY = paddingTop;
            int barH = h - paddingTop - paddingBottom;

            g2.setColor(colors.border);
            g2.fillRoundRect(paddingLeft, barY, chartW, barH, 6, 6);

            if (allocations.isEmpty()) {
                g2.setColor(colors.text);
                g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
                FontMetrics fm = g2.getFontMetrics();
                String msg = isAverageMode ? "No study sessions logged in this period." : "No study sessions logged on this study day.";
                g2.drawString(msg, (w - fm.stringWidth(msg)) / 2, barY + barH / 2 + 5);
                g2.dispose();
                return;
            }

            int boundaryMin = StudyDayService.toMinutes(boundary);

            if (isAverageMode) {
                // 1. Draw Density Heatmap relative to boundary
                int[] minuteCounts = new int[1440];
                java.util.List<java.util.Set<LocalDate>> activeDatesPerMinute = new ArrayList<>(1440);
                for (int m = 0; m < 1440; m++) {
                    activeDatesPerMinute.add(new java.util.HashSet<>());
                }
                for (SessionAllocation alloc : allocations) {
                    LocalDate date = alloc.getStudyDate();
                    LocalDateTime dayStart = StudyDayService.getDayStart(date, boundary);
                    int startOffset = (int) Math.max(0, java.time.Duration.between(dayStart, alloc.getIntervalStart()).toMinutes());
                    int endOffset = (int) Math.min(1439, java.time.Duration.between(dayStart, alloc.getIntervalEnd()).toMinutes());
                    for (int m = startOffset; m <= endOffset; m++) {
                        activeDatesPerMinute.get(m).add(date);
                    }
                }
                for (int m = 0; m < 1440; m++) {
                    minuteCounts[m] = activeDatesPerMinute.get(m).size();
                }

                g2.setClip(new java.awt.geom.RoundRectangle2D.Float(paddingLeft, barY, chartW, barH, 6, 6));
                java.awt.Color accent = colors.accent;
                for (int x = paddingLeft; x < w - paddingRight; x++) {
                    double ratio = (double) (x - paddingLeft) / chartW;
                    int offsetMin = (int) (ratio * 1440);
                    if (offsetMin < 0) offsetMin = 0;
                    if (offsetMin >= 1440) offsetMin = 1439;

                    int count = minuteCounts[offsetMin];
                    if (count > 0) {
                        double prob = (double) count / daysInPeriod;
                        int alpha = (int) (prob * 255.0);
                        if (alpha > 255) alpha = 255;
                        if (alpha < 0) alpha = 0;
                        g2.setColor(new java.awt.Color(accent.getRed(), accent.getGreen(), accent.getBlue(), alpha));
                        g2.drawLine(x, barY, x, barY + barH);
                    }
                }
                g2.setClip(null);

                // 2. Draw Ticks starting at study-day boundary (every 3 hours)
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                g2.setColor(colors.text);
                FontMetrics fm = g2.getFontMetrics();

                for (int offsetHour = 0; offsetHour <= 24; offsetHour += 3) {
                    double ratio = (double) offsetHour / 24.0;
                    int tickX = paddingLeft + (int) (ratio * chartW);

                    g2.setColor(colors.border);
                    g2.drawLine(tickX, barY + barH, tickX, barY + barH + 4);

                    int actualMin = (boundaryMin + offsetHour * 60) % 1440;
                    g2.setColor(colors.text);
                    String tickLabel = String.format("%02d:%02d", actualMin / 60, actualMin % 60);
                    int lblW = fm.stringWidth(tickLabel);
                    int lblX = Math.max(2, Math.min(w - lblW - 2, tickX - lblW / 2));
                    g2.drawString(tickLabel, lblX, barY + barH + 16);
                }
            } else {
                LocalDateTime timelineStart = StudyDayService.getDayStart(targetDate, boundary);
                LocalDateTime timelineEnd = StudyDayService.getDayEnd(targetDate, boundary);

                long totalTimelineSec = java.time.Duration.between(timelineStart, timelineEnd).toSeconds();
                if (totalTimelineSec <= 0) totalTimelineSec = 1;

                g2.setClip(new java.awt.geom.RoundRectangle2D.Float(paddingLeft, barY, chartW, barH, 6, 6));
                for (SessionAllocation alloc : allocations) {
                    long offsetStartSec = java.time.Duration.between(timelineStart, alloc.getIntervalStart()).toSeconds();
                    long sessionSpanSec = java.time.Duration.between(alloc.getIntervalStart(), alloc.getIntervalEnd()).toSeconds();

                    int x = paddingLeft + (int) (((double) offsetStartSec / totalTimelineSec) * chartW);
                    int sessionW = (int) (((double) sessionSpanSec / totalTimelineSec) * chartW);
                    if (sessionW < 4) sessionW = 4;

                    g2.setColor(colors.accent);
                    g2.fillRoundRect(x, barY, sessionW, barH, 4, 4);

                    long activeSec = alloc.getAllocatedActiveSeconds();
                    long midSessionBreakSec = Math.max(0, sessionSpanSec - activeSec);
                    if (midSessionBreakSec > 0 && sessionW > 10) {
                        double ratio = (double) midSessionBreakSec / sessionSpanSec;
                        int breakW = (int) (sessionW * ratio);
                        int breakX = x + sessionW - breakW;
                        g2.setColor(new Color(128, 128, 128, 180));
                        g2.fillRoundRect(breakX, barY + 2, breakW, barH - 4, 3, 3);
                    }
                }
                g2.setClip(null);

                g2.setColor(colors.text);
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                FontMetrics fm = g2.getFontMetrics();

                for (int offsetHour = 0; offsetHour <= 24; offsetHour += 3) {
                    LocalDateTime tickTime = timelineStart.plusHours(offsetHour);
                    long offsetSec = java.time.Duration.between(timelineStart, tickTime).toSeconds();
                    int tickX = paddingLeft + (int) (((double) offsetSec / totalTimelineSec) * chartW);

                    g2.setColor(colors.border);
                    g2.drawLine(tickX, barY + barH, tickX, barY + barH + 4);

                    g2.setColor(colors.text);
                    String timeLabel = tickTime.toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
                    int lblW = fm.stringWidth(timeLabel);
                    int lblX = Math.max(2, Math.min(w - lblW - 2, tickX - lblW / 2));
                    g2.drawString(timeLabel, lblX, barY + barH + 16);
                }
            }
            g2.dispose();
        }
    }

    private javax.swing.JComponent createAiAssistantPanel() {
        // Main key setup card
        JPanel setupCard = new JPanel(new GridBagLayout());
        setupCard.setName("summaryPanel"); // inherits cardBg from theme
        setupCard.setBorder(BorderFactory.createEmptyBorder(32, 32, 32, 32));
        
        JPanel setupInner = new JPanel(new GridBagLayout());
        setupInner.setName("summaryPanel");
        
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(12, 12, 12, 12);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0;
        gbc.gridy = 0;
        
        JLabel titleLabelSetup = new JLabel("🔑 AI Assistant Configuration", SwingConstants.CENTER);
        titleLabelSetup.setFont(new Font("SansSerif", Font.BOLD, 18));
        setupInner.add(titleLabelSetup, gbc);
        
        gbc.gridy = 1;
        JLabel descLabel = new JLabel("<html><div style='text-align: center; width: 360px;'>"
            + "Connect your OpenRouter account to enable personalized study coaching, workload analysis, "
            + "and focus insights based on your logged sessions data.</div></html>", SwingConstants.CENTER);
        descLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        setupInner.add(descLabel, gbc);
        
        gbc.gridy = 2;
        JLabel privacyLabel = new JLabel("<html><div style='text-align: center; width: 360px; color: #155724; background-color: #d4edda; border: 1px solid #c3e6cb; padding: 10px;'>"
            + "🔒 <b>Local-First Privacy</b>: Your API key is stored securely in your user home folder "
            + "(<code>~/.timelogger_openrouter_key</code>) and is never sent to any server except the "
            + "official OpenRouter endpoint.</div></html>", SwingConstants.CENTER);
        privacyLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        setupInner.add(privacyLabel, gbc);
        
        gbc.gridy = 3;
        JPanel keyInputPanel = new JPanel(new BorderLayout(8, 0));
        keyInputPanel.setOpaque(false);
        JLabel keyLabel = new JLabel("API Key: ");
        keyLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        keyInputPanel.add(keyLabel, BorderLayout.WEST);
        openRouterKeyField.setEchoChar('•');
        openRouterKeyField.setPreferredSize(new Dimension(280, 28));
        keyInputPanel.add(openRouterKeyField, BorderLayout.CENTER);
        setupInner.add(keyInputPanel, gbc);
        
        gbc.gridy = 4;
        ModernButton saveKeyBtn = new ModernButton("Save API Key");
        saveKeyBtn.setPreferredSize(new Dimension(150, 32));
        saveKeyBtn.addActionListener(e -> {
            String key = new String(openRouterKeyField.getPassword()).trim();
            if (key.isEmpty()) {
                JOptionPane.showMessageDialog(this, "API Key cannot be empty.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            try {
                storageService.saveOpenRouterApiKey(key);
                showChatInterface();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Failed to save key: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        setupInner.add(saveKeyBtn, gbc);
        
        gbc.gridy = 5;
        JLabel linkLabel = new JLabel("<html><div style='text-align: center;'>Don't have an API key? <a href='https://openrouter.ai/keys'>Get one from OpenRouter</a> (free models available)</div></html>", SwingConstants.CENTER);
        linkLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        linkLabel.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
        linkLabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                try {
                    java.awt.Desktop.getDesktop().browse(new java.net.URI("https://openrouter.ai/keys"));
                } catch (Exception ex) {
                    ex.printStackTrace();
                }
            }
        });
        setupInner.add(linkLabel, gbc);
        
        // Center the inner panel in setupCard
        setupCard.add(setupInner, new GridBagConstraints());
        
        // Chat panel card
        JPanel chatCard = new JPanel(new BorderLayout(12, 12));
        chatCard.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        
        // Top Toolbar
        JPanel topToolbar = new JPanel(new BorderLayout(8, 8));
        topToolbar.setOpaque(false);
        
        JPanel titlePanel = new JPanel(new GridLayout(2, 1, 2, 2));
        titlePanel.setOpaque(false);
        JLabel titleLabel = new JLabel("🤖 Study Coach", SwingConstants.LEFT);
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        titlePanel.add(titleLabel);
        
        JPanel modelSelectionPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        modelSelectionPanel.setOpaque(false);
        JLabel modelLabel = new JLabel("Model:", SwingConstants.LEFT);
        modelLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        modelLabel.setForeground(Color.GRAY);
        modelSelectionPanel.add(modelLabel);

        JComboBox<String> modelCombo = new JComboBox<>(StorageService.AVAILABLE_OPENROUTER_MODELS.toArray(new String[0]));
        modelCombo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        modelCombo.setPreferredSize(new Dimension(280, 22));
        
        String savedModel = storageService.loadOpenRouterModel();
        modelCombo.setSelectedItem(savedModel);
        
        modelCombo.addActionListener(e -> {
            String selected = (String) modelCombo.getSelectedItem();
            if (selected != null) {
                storageService.saveOpenRouterModel(selected);
            }
        });
        modelSelectionPanel.add(modelCombo);
        titlePanel.add(modelSelectionPanel);
        
        topToolbar.add(titlePanel, BorderLayout.WEST);
        
        JPanel topButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        topButtons.setOpaque(false);
        
        ModernButton changeKeyBtn = new ModernButton("Change API Key");
        changeKeyBtn.setPreferredSize(new Dimension(120, 26));
        changeKeyBtn.addActionListener(e -> {
            int res = JOptionPane.showConfirmDialog(this, "Are you sure you want to change your API key?", "Change Key", JOptionPane.YES_NO_OPTION);
            if (res == JOptionPane.YES_OPTION) {
                storageService.saveOpenRouterApiKey("");
                openRouterKeyField.setText("");
                java.awt.CardLayout cl = (java.awt.CardLayout) aiCardPanel.getLayout();
                cl.show(aiCardPanel, "KEY_SETUP");
            }
        });
        
        ModernButton clearChatBtn = new ModernButton("Clear Chat");
        clearChatBtn.setPreferredSize(new Dimension(100, 26));
        clearChatBtn.addActionListener(e -> {
            aiChatHistoryList.clear();
            addSystemWelcomeMessage();
            saveChatHistory();
            rebuildChatHtml();
        });
        
        topButtons.add(changeKeyBtn);
        topButtons.add(clearChatBtn);
        topToolbar.add(topButtons, BorderLayout.EAST);
        chatCard.add(topToolbar, BorderLayout.NORTH);
        
        // Chat log scroll pane
        aiChatLogPane.setContentType("text/html");
        aiChatLogPane.setEditable(false);
        aiChatLogPane.putClientProperty(javax.swing.JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        
        JScrollPane logScroll = new JScrollPane(aiChatLogPane);
        logScroll.setBorder(BorderFactory.createEmptyBorder()); // Zero border looks much cleaner!
        chatCard.add(logScroll, BorderLayout.CENTER);
        
        // Bottom send pane with suggestions
        JPanel bottomContainer = new JPanel(new BorderLayout(6, 6));
        bottomContainer.setOpaque(false);
        
        // Suggestions panel
        JPanel suggestionPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        suggestionPanel.setOpaque(false);
        
        String[][] suggestions = {
            {"🔥 Burnout Risk", "Check if I am at risk of burnout based on my study hours and breaks."},
            {"📊 Stats Summary", "Summarize my study statistics and streaks for the last 3 days."},
            {"💡 Focus Tips", "Provide some actionable advice to improve my cognitive focus score."}
        };
        
        for (String[] sug : suggestions) {
            ModernButton chip = new ModernButton(sug[0]);
            chip.setFont(new Font("SansSerif", Font.PLAIN, 10));
            chip.setPreferredSize(new Dimension(120, 22));
            chip.addActionListener(e -> {
                aiInputTextArea.setText(sug[1]);
                sendChatToAI();
            });
            suggestionPanel.add(chip);
        }
        bottomContainer.add(suggestionPanel, BorderLayout.NORTH);
        
        // Padded Modern Input Bar
        JPanel inputBar = new JPanel(new BorderLayout(8, 0));
        inputBar.setName("summaryPanel"); // inherits cardBg from theme
        inputBar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Color.LIGHT_GRAY, 1),
            BorderFactory.createEmptyBorder(6, 10, 6, 10)
        ));
        
        aiInputTextArea.setFont(new Font("SansSerif", Font.PLAIN, 13));
        aiInputTextArea.setBorder(BorderFactory.createEmptyBorder());
        aiInputTextArea.setOpaque(false);
        aiInputTextArea.addActionListener(e -> sendChatToAI());
        inputBar.add(aiInputTextArea, BorderLayout.CENTER);
        
        aiSendBtn.setPreferredSize(new Dimension(75, 26));
        aiSendBtn.addActionListener(e -> sendChatToAI());
        inputBar.add(aiSendBtn, BorderLayout.EAST);
        
        bottomContainer.add(inputBar, BorderLayout.CENTER);
        
        aiStatusLabel.setFont(new Font("SansSerif", Font.ITALIC, 11));
        aiStatusLabel.setForeground(Color.GRAY);
        bottomContainer.add(aiStatusLabel, BorderLayout.SOUTH);
        
        chatCard.add(bottomContainer, BorderLayout.SOUTH);
        
        // Add to main card panel
        aiCardPanel.add(setupCard, "KEY_SETUP");
        aiCardPanel.add(chatCard, "CHAT");
        
        // Check if key is already saved
        String savedKey = storageService.loadOpenRouterApiKey();
        if (savedKey.isEmpty()) {
            java.awt.CardLayout cl = (java.awt.CardLayout) aiCardPanel.getLayout();
            cl.show(aiCardPanel, "KEY_SETUP");
        } else {
            openRouterKeyField.setText(savedKey);
            javax.swing.SwingUtilities.invokeLater(this::showChatInterface);
        }
        
        return aiCardPanel;
    }

    private void showChatInterface() {
        java.awt.CardLayout cl = (java.awt.CardLayout) aiCardPanel.getLayout();
        cl.show(aiCardPanel, "CHAT");
        if (aiChatHistoryList.isEmpty()) {
            aiChatHistoryList.addAll(loadChatHistory());
            if (aiChatHistoryList.isEmpty()) {
                addSystemWelcomeMessage();
            }
        }
        rebuildChatHtml();
    }

    private void addSystemWelcomeMessage() {
        aiChatHistoryList.add(new ChatTurn("assistant", 
            "Hello! I am your AI Study Coach. I can help analyze your logged hours, " +
            "study habits, subject/chapter breakdown, and revision topics. Ask me questions like:\n\n" +
            "- **\"Am I at risk of burnout based on my breaks?\"**\n" +
            "- **\"Which chapters should I prioritize?\"**\n" +
            "- **\"Summarize my study statistics for the last 3 days.\"**"));
    }

    private String compileAIPromptContext() {
        StringBuilder sb = new StringBuilder();
        sb.append("You are the AI Study Coach for Time Logger. Below is the user's complete local study and tracking data. ");
        sb.append("Use this data to answer their questions accurately, provide personalized coaching, identify habit trends, ");
        sb.append("and suggest productivity improvements. There are no privacy restrictions on this data; analyze all of it.\n\n");
        
        List<SessionRecord> allSessions = storageService.loadSessions();
        
        // --- All-Time Summary Stats ---
        long allTimeSessions = allSessions.size();
        double allTimeHours = allSessions.stream().mapToLong(SessionRecord::getDurationSeconds).sum() / 3600.0;
        String firstSessionDate = allSessions.isEmpty() ? "N/A" : allSessions.stream().map(SessionRecord::getStartTime).min(java.util.Comparator.naturalOrder()).get().toLocalDate().toString();
        String lastSessionDate = allSessions.isEmpty() ? "N/A" : allSessions.stream().map(SessionRecord::getStartTime).max(java.util.Comparator.naturalOrder()).get().toLocalDate().toString();
        List<String> subjects = storageService.loadSubjects();

        long allTimeActiveSec = allSessions.stream().mapToLong(SessionRecord::getDurationSeconds).sum();
        long allTimeSpanSec = 0;
        for (SessionRecord s : allSessions) {
            long span = java.time.Duration.between(s.getStartTime(), s.getEndTime()).toSeconds();
            allTimeSpanSec += span;
        }
        long allTimeMidSessionBreaks = Math.max(0, allTimeSpanSec - allTimeActiveSec);
        int allTimeXpGained = (int) Math.round(allTimeActiveSec / 60.0);
        int allTimeXpDeducted = (int) Math.round(allTimeMidSessionBreaks / 60.0 * 0.25);
        int allTimeNetXp = allTimeXpGained - allTimeXpDeducted;
        
        sb.append("### ALL-TIME SUMMARY & SYSTEM METRICS:\n");
        sb.append("- Total Logged Sessions (All-Time): ").append(allTimeSessions).append("\n");
        sb.append("- Total Tracked Hours (All-Time): ").append(String.format("%.2f hrs\n", allTimeHours));
        sb.append("- Total Net XP (All-Time): ").append(String.format("%d XP (Gained: +%d, Deducted: -%d)\n", allTimeNetXp, allTimeXpGained, allTimeXpDeducted));
        sb.append("- Tracking Active Period: From ").append(firstSessionDate).append(" to ").append(lastSessionDate).append("\n");
        sb.append("- Configured Subject List: ").append(String.join(", ", subjects)).append("\n\n");

        sb.append("### STUDY METRICS OVERVIEW (Last 7 Days):\n");
        
        LocalDate today = LocalDate.now();
        LocalDate sevenDaysAgo = today.minusDays(6);
        
        List<SessionRecord> recentSessions = allSessions.stream()
            .filter(s -> !s.getStartTime().toLocalDate().isBefore(sevenDaysAgo) && !s.getStartTime().toLocalDate().isAfter(today))
            .collect(Collectors.toList());
            
        double totalHours = recentSessions.stream()
            .mapToLong(SessionRecord::getDurationSeconds)
            .sum() / 3600.0;
        sb.append("- Total Hours Tracked: ").append(String.format("%.2f hrs\n", totalHours));
        
        java.util.Set<LocalDate> activeDates = recentSessions.stream()
            .map(s -> s.getStartTime().toLocalDate())
            .collect(Collectors.toSet());
        sb.append("- Active Days: ").append(activeDates.size()).append(" / 7 days\n");
        
        GoalStreakStats streakStats = calculateGoalStreakStats();
        sb.append("- Current Streak: ").append(streakStats.currentStreak).append(" days\n");
        sb.append("- Max Streak: ").append(streakStats.maxStreak).append(" days\n");
        sb.append("- Today's Goal Progress: ").append(streakStats.todayMinutes).append(" / ").append(streakStats.dailyGoalMinutes).append(" mins (Goal Met: ").append(streakStats.todayGoalMet).append(")\n");
        
        // Calculate burnout risk & productivity using same formulas
        double totalBreakRatioSum = 0;
        int activeDaysWithSessions = 0;
        java.util.Map<LocalDate, List<SessionRecord>> sessionsByDate = recentSessions.stream()
            .collect(Collectors.groupingBy(s -> s.getStartTime().toLocalDate()));
        for (java.util.Map.Entry<LocalDate, List<SessionRecord>> entry : sessionsByDate.entrySet()) {
            List<SessionRecord> dailySessions = new ArrayList<>(entry.getValue());
            dailySessions.sort(java.util.Comparator.comparing(SessionRecord::getStartTime));
            long activeSeconds = dailySessions.stream().mapToLong(SessionRecord::getDurationSeconds).sum();
            long breakSeconds = 0;
            for (int i = 0; i < dailySessions.size() - 1; i++) {
                LocalDateTime endPrev = dailySessions.get(i).getEndTime();
                LocalDateTime startNext = dailySessions.get(i+1).getStartTime();
                long gap = java.time.Duration.between(endPrev, startNext).toSeconds();
                if (gap > 0) {
                    breakSeconds += gap;
                }
            }
            if (activeSeconds > 0) {
                totalBreakRatioSum += (double) breakSeconds / activeSeconds;
                activeDaysWithSessions++;
            }
        }
        double avgBreakRatio = activeDaysWithSessions > 0 ? (totalBreakRatioSum / activeDaysWithSessions) : 1.0;
        
        double burnoutScore = totalHours * 1.5;
        if (activeDates.size() > 0 && avgBreakRatio < 0.15) {
            burnoutScore += 20.0;
        }
        int riskPercent = (int) Math.max(0, Math.min(100, burnoutScore));
        sb.append("- Burnout Risk Score: ").append(riskPercent).append("%\n");
        
        double dailyGoalHrs = streakStats.dailyGoalMinutes / 60.0;
        double targetHours = dailyGoalHrs * 7.0;
        double goalAchievementRate = targetHours > 0 ? Math.min(1.0, totalHours / targetHours) : 1.0;
        double pacingFactor = 1.0 - (riskPercent / 200.0);
        int prodIndex = (int) (goalAchievementRate * pacingFactor * 100.0);
        sb.append("- Productivity Index: ").append(prodIndex).append(" / 100\n");
        
        long totalActiveSec = recentSessions.stream().mapToLong(SessionRecord::getDurationSeconds).sum();
        double avgAttentionSpanMin = 0;
        double avgFocusScore = 0;
        if (!recentSessions.isEmpty()) {
            avgFocusScore = recentSessions.stream().mapToInt(this::calculateSessionFocusScore).average().orElse(0.0);
            avgAttentionSpanMin = recentSessions.stream().mapToDouble(s -> {
                long activeSec = s.getDurationSeconds();
                int pauses = getSessionPauseCount(s);
                double avgBlockMin = (activeSec / (double) (pauses + 1)) / 60.0;
                double[] targets = getSessionOptimalMinTargets(s);
                double minTarget = targets[0];
                return avgBlockMin * (35.0 / minTarget);
            }).average().orElse(0.0);
        }
        sb.append("- Avg Attention Span: ").append(String.format("%.1f mins\n", avgAttentionSpanMin));
        sb.append("- Cognitive Focus Score: ").append(String.format("%.1f / 100\n", avgFocusScore));

        long recentSpanSec = 0;
        for (SessionRecord s : recentSessions) {
            long span = java.time.Duration.between(s.getStartTime(), s.getEndTime()).toSeconds();
            recentSpanSec += span;
        }
        long recentMidSessionBreaks = Math.max(0, recentSpanSec - totalActiveSec);
        int recentXpGained = (int) Math.round(totalActiveSec / 60.0);
        int recentXpDeducted = (int) Math.round(recentMidSessionBreaks / 60.0 * 0.25);
        int recentNetXp = recentXpGained - recentXpDeducted;
        double avgRecentXp = activeDates.size() > 0 ? (double) recentNetXp / activeDates.size() : 0.0;
        sb.append("- 7-Day Net XP: ").append(String.format("%d XP (Gained: +%d, Deducted: -%d)\n", recentNetXp, recentXpGained, recentXpDeducted));
        sb.append("- Avg XP / Active Day: ").append(String.format("%.1f XP/day\n", avgRecentXp));
        
        // Subject Breakdown
        sb.append("\n### SUBJECT & CHAPTER BREAKDOWN (Last 7 Days):\n");
        java.util.Map<String, Long> subjectDurations = new java.util.HashMap<>();
        for (SessionRecord s : recentSessions) {
            String subj = s.getSubject();
            subjectDurations.put(subj, subjectDurations.getOrDefault(subj, 0L) + s.getDurationSeconds());
        }
        for (java.util.Map.Entry<String, Long> entry : subjectDurations.entrySet()) {
            sb.append("- ").append(entry.getKey()).append(": ").append(formatDuration(entry.getValue())).append("\n");
        }
        
        // Revision Topics
        sb.append("\n### REVISION TOPICS (Last 7 Days):\n");
        java.util.Map<String, Long> revisionDurations = new java.util.HashMap<>();
        for (SessionRecord s : recentSessions) {
            String desc = s.getDescription();
            if (desc.startsWith("Revision: ")) {
                String topic = desc.substring("Revision: ".length()).trim();
                if (topic.isEmpty()) topic = "General/Unnamed";
                revisionDurations.put(topic, revisionDurations.getOrDefault(topic, 0L) + s.getDurationSeconds());
            }
        }
        if (revisionDurations.isEmpty()) {
            sb.append("- No revision sessions tracked yet.\n");
        } else {
            for (java.util.Map.Entry<String, Long> entry : revisionDurations.entrySet()) {
                sb.append("- ").append(entry.getKey()).append(": ").append(formatDuration(entry.getValue())).append("\n");
            }
        }
        
        // Recent Session Details (Increase limit to 120)
        sb.append("\n### RECENT SESSION LOGS (Last 120 Records):\n");
        List<SessionRecord> sortedAll = new ArrayList<>(allSessions);
        sortedAll.sort((s1, s2) -> s2.getStartTime().compareTo(s1.getStartTime())); // newest first
        int limit = Math.min(120, sortedAll.size());
        for (int i = 0; i < limit; i++) {
            SessionRecord s = sortedAll.get(i);
            sb.append(String.format("- [%s] Subj: %s, Duration: %s, Type: %s, Desc: %s (Pauses: %d)\n",
                s.getStartTime().toLocalDate().toString(),
                s.getSubject(),
                formatDuration(s.getDurationSeconds()),
                s.getType().name(),
                s.getDescription(),
                s.getPauseCount()
            ));
        }
        
        sb.append("\nWhen answering, respond concisely using markdown formatting. High contrast or bullet points are encouraged. Do not refer to internal implementation details unless asked.");
        return sb.toString();
    }

    private void sendChatToAI() {
        String userInput = aiInputTextArea.getText().trim();
        if (userInput.isEmpty()) return;
        
        aiInputTextArea.setText("");
        aiInputTextArea.setEnabled(false);
        aiSendBtn.setEnabled(false);
        aiStatusLabel.setText("Thinking...");
        
        aiChatHistoryList.add(new ChatTurn("user", userInput));
        saveChatHistory();
        rebuildChatHtml();
        
        new Thread(() -> {
            try {
                String apiKey = storageService.loadOpenRouterApiKey();
                if (apiKey.isEmpty()) {
                    javax.swing.SwingUtilities.invokeLater(() -> {
                        aiStatusLabel.setText("API key missing. Please reset API key.");
                        aiInputTextArea.setEnabled(true);
                        aiSendBtn.setEnabled(true);
                    });
                    return;
                }
                
                // Build payload
                String selectedModel = storageService.loadOpenRouterModel();
                StringBuilder json = new StringBuilder();
                json.append("{\n");
                json.append("  \"model\": \"").append(escapeJson(selectedModel)).append("\",\n");
                json.append("  \"messages\": [\n");
                
                String systemContext = compileAIPromptContext();
                json.append("    {\"role\": \"system\", \"content\": \"").append(escapeJson(systemContext)).append("\"}");
                
                for (ChatTurn turn : aiChatHistoryList) {
                    json.append(",\n");
                    json.append("    {\"role\": \"").append(escapeJson(turn.role)).append("\", \"content\": \"").append(escapeJson(turn.text)).append("\"}");
                }
                
                json.append("\n  ]\n");
                json.append("}");
                
                java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(15))
                    .build();
                    
                java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                    .uri(java.net.URI.create("https://openrouter.ai/api/v1/chat/completions"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("HTTP-Referer", "http://localhost")
                    .header("X-Title", "Time Logger")
                    .POST(java.net.http.HttpRequest.BodyPublishers.ofString(json.toString(), java.nio.charset.StandardCharsets.UTF_8))
                    .build();
                    
                java.net.http.HttpResponse<String> response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
                
                if (response.statusCode() == 200) {
                    String responseBody = response.body();
                    String aiText = parseOpenRouterResponseText(responseBody);
                    javax.swing.SwingUtilities.invokeLater(() -> {
                        aiChatHistoryList.add(new ChatTurn("assistant", aiText));
                        saveChatHistory();
                        rebuildChatHtml();
                        aiStatusLabel.setText(" ");
                        aiInputTextArea.setEnabled(true);
                        aiSendBtn.setEnabled(true);
                        aiInputTextArea.requestFocusInWindow();
                    });
                } else {
                    String errBody = response.body();
                    String errMsg = "Error: API returned status " + response.statusCode();
                    if (errBody != null && !errBody.trim().isEmpty()) {
                        String parsedErr = parseOpenRouterResponseText(errBody);
                        if (parsedErr != null && !parsedErr.startsWith("Error:")) {
                            errMsg = parsedErr;
                        }
                    }
                    final String finalErrMsg = errMsg;
                    javax.swing.SwingUtilities.invokeLater(() -> {
                        aiStatusLabel.setText(finalErrMsg);
                        aiInputTextArea.setEnabled(true);
                        aiSendBtn.setEnabled(true);
                    });
                }
            } catch (Exception ex) {
                String errMsg = "Connection error: " + ex.getMessage();
                if (ex instanceof java.net.http.HttpConnectTimeoutException || ex instanceof java.net.SocketTimeoutException) {
                    errMsg = "Connection timeout. Please check your internet connection.";
                }
                final String finalErrMsg = errMsg;
                javax.swing.SwingUtilities.invokeLater(() -> {
                    aiStatusLabel.setText(finalErrMsg);
                    aiInputTextArea.setEnabled(true);
                    aiSendBtn.setEnabled(true);
                });
            }
        }).start();
    }

    private String parseOpenRouterResponseText(String json) {
        if (json == null) return "";
        
        int choicesIdx = json.indexOf("\"choices\"");
        if (choicesIdx == -1) {
            int errorIdx = json.indexOf("\"error\"");
            if (errorIdx != -1) {
                int messageIdx = json.indexOf("\"message\"", errorIdx);
                if (messageIdx != -1) {
                    int contentStart = json.indexOf("\"", messageIdx + 9);
                    if (contentStart != -1) {
                        int contentEnd = json.indexOf("\"", contentStart + 1);
                        while (contentEnd != -1 && json.charAt(contentEnd - 1) == '\\') {
                            contentEnd = json.indexOf("\"", contentEnd + 1);
                        }
                        if (contentEnd != -1) {
                            String errMsg = unescapeJson(json.substring(contentStart + 1, contentEnd));
                            int rawIdx = json.indexOf("\"raw\"", errorIdx);
                            if (rawIdx != -1) {
                                int rawStart = json.indexOf("\"", rawIdx + 5);
                                if (rawStart != -1) {
                                    int rawEnd = json.indexOf("\"", rawStart + 1);
                                    while (rawEnd != -1 && json.charAt(rawEnd - 1) == '\\') {
                                        rawEnd = json.indexOf("\"", rawEnd + 1);
                                    }
                                    if (rawEnd != -1) {
                                        errMsg = unescapeJson(json.substring(rawStart + 1, rawEnd));
                                    }
                                }
                            }
                            return "API Error: " + errMsg;
                        }
                    }
                }
            }
            return "Error: Unexpected API response format.";
        }
        
        int contentIdx = json.indexOf("\"content\"", choicesIdx);
        if (contentIdx == -1) {
            return "Error: Could not find content in choices.";
        }
        
        int colonIdx = json.indexOf(":", contentIdx);
        if (colonIdx == -1) {
            return "Error: Invalid JSON response format.";
        }
        
        int valueStart = json.indexOf("\"", colonIdx);
        if (valueStart == -1) {
            return "Error: Invalid JSON value format.";
        }
        
        int valueEnd = json.indexOf("\"", valueStart + 1);
        while (valueEnd != -1 && json.charAt(valueEnd - 1) == '\\') {
            valueEnd = json.indexOf("\"", valueEnd + 1);
        }
        
        if (valueEnd == -1) {
            return "Error: Unterminated string in JSON response.";
        }
        
        String rawContent = json.substring(valueStart + 1, valueEnd);
        String unescaped = unescapeJson(rawContent);
        unescaped = unescaped.replaceAll("(?i)\\b(\\w+n)['\u2019](?:s|re|or)\\b", "$1't");
        return unescaped;
    }

    private String unescapeJson(String str) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            if (ch == '\\' && i + 1 < str.length()) {
                char next = str.charAt(i + 1);
                switch (next) {
                    case '"': sb.append('"'); i++; break;
                    case '\\': sb.append('\\'); i++; break;
                    case '/': sb.append('/'); i++; break;
                    case 'b': sb.append('\b'); i++; break;
                    case 'f': sb.append('\f'); i++; break;
                    case 'n': sb.append('\n'); i++; break;
                    case 'r': sb.append('\r'); i++; break;
                    case 't': sb.append('\t'); i++; break;
                    case 'u':
                        if (i + 5 < str.length()) {
                            String hex = str.substring(i + 2, i + 6);
                            try {
                                char unicode = (char) Integer.parseInt(hex, 16);
                                sb.append(unicode);
                                i += 5;
                            } catch (NumberFormatException e) {
                                sb.append('\\');
                            }
                        } else {
                            sb.append('\\');
                        }
                        break;
                    default:
                        sb.append('\\');
                }
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private String escapeJson(String value) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\b': sb.append("\\b"); break;
                case '\f': sb.append("\\f"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (ch < ' ') {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
            }
        }
        return sb.toString();
    }

    private void rebuildChatHtml() {
        ThemeManager.AppTheme theme = ThemeManager.loadTheme();
        ThemeManager.ThemeColors colors = ThemeManager.getColors(theme);
        
        if (aiChatLogPane != null) {
            aiChatLogPane.setBackground(colors.bg);
        }
        
        String hexBg = toHexString(colors.bg);
        String hexText = toHexString(colors.text);
        
        String userBubbleBg;
        String userBubbleText;
        String aiBubbleBg;
        String aiBubbleText;
        
        if (theme == ThemeManager.AppTheme.DARK) {
            userBubbleBg = "#1f58a6";
            userBubbleText = "#ffffff";
            aiBubbleBg = "#2d2d34";
            aiBubbleText = "#f0f0f5";
        } else if (theme == ThemeManager.AppTheme.HIGH_CONTRAST) {
            userBubbleBg = "#000000";
            userBubbleText = "#ffff00";
            aiBubbleBg = "#000000";
            aiBubbleText = "#ffffff";
        } else { // LIGHT
            userBubbleBg = "#e3f2fd"; // Soft blue bubble
            userBubbleText = "#0d47a1"; // Dark blue text
            aiBubbleBg = "#ffffff";
            aiBubbleText = "#212529";
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("<html><body style='background-color: ").append(hexBg)
          .append("; color: ").append(hexText)
          .append("; font-family: sans-serif; font-size: 12px; line-height: 1.4; margin: 10px;'>");
          
        for (ChatTurn turn : aiChatHistoryList) {
            boolean isUser = "user".equals(turn.role);
            String align = isUser ? "right" : "left";
            String bubbleBg = isUser ? userBubbleBg : aiBubbleBg;
            String bubbleText = isUser ? userBubbleText : aiBubbleText;
            String borderStyle = (theme == ThemeManager.AppTheme.HIGH_CONTRAST) ? "border: 1px solid #ffffff;" : "border: 1px solid " + toHexString(colors.border) + ";";
            
            sb.append("<table width='100%' cellpadding='0' cellspacing='0' border='0' style='margin-bottom: 10px;'>")
              .append("<tr><td align='").append(align).append("'>");
              
            sb.append("<div style='background-color: ").append(bubbleBg)
              .append("; color: ").append(bubbleText)
              .append("; ").append(borderStyle)
              .append(" padding: 10px 14px; max-width: 80%; font-family: sans-serif;'>");
            
            if (isUser) {
                sb.append(escapeHtml(turn.text).replace("\n", "<br>"));
            } else {
                sb.append(markdownToHtml(turn.text));
            }
            
            sb.append("</div>");
            sb.append("</td></tr></table>");
        }
        
        sb.append("</body></html>");
        
        aiChatLogPane.setText(sb.toString());
        
        javax.swing.SwingUtilities.invokeLater(() -> {
            aiChatLogPane.setCaretPosition(aiChatLogPane.getDocument().getLength());
        });
    }

    private String toHexString(Color color) {
        return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("'", "&#x27;");
    }

    private String markdownToHtml(String markdown) {
        if (markdown == null) return "";
        
        String[] lines = markdown.split("\n");
        StringBuilder html = new StringBuilder();
        boolean inList = false;
        boolean inOrderedList = false;
        boolean inCodeBlock = false;
        boolean inTable = false;
        
        ThemeManager.AppTheme theme = ThemeManager.loadTheme();
        String codeBg = (theme == ThemeManager.AppTheme.DARK) ? "#3a3a42" : ((theme == ThemeManager.AppTheme.HIGH_CONTRAST) ? "#000000" : "#e9ecef");
        String codeColor = (theme == ThemeManager.AppTheme.HIGH_CONTRAST) ? "#ffff00" : (theme == ThemeManager.AppTheme.DARK ? "#f0f0f5" : "#212529");
        String codeBorder = (theme == ThemeManager.AppTheme.HIGH_CONTRAST) ? "1px solid #ffffff" : "1px solid " + toHexString(ThemeManager.getColors(theme).border);
        
        for (String line : lines) {
            String trimmed = line.trim();
            
            // Handle code blocks (e.g., ```java)
            if (trimmed.startsWith("```")) {
                if (inTable) { html.append("</table>"); inTable = false; }
                if (inCodeBlock) {
                    html.append("</div>");
                    inCodeBlock = false;
                } else {
                    html.append("<div style='background-color: ").append(codeBg)
                        .append("; color: ").append(codeColor)
                        .append("; border: ").append(codeBorder)
                        .append("; padding: 6px; font-family: monospace; white-space: pre; margin-top: 4px; margin-bottom: 4px;'>");
                    inCodeBlock = true;
                }
                continue;
            }
            
            if (inCodeBlock) {
                html.append(escapeHtml(line)).append("<br>");
                continue;
            }
            
            // Handle Markdown Tables
            boolean isTableRow = trimmed.startsWith("|") && trimmed.contains("|");
            if (isTableRow) {
                boolean isSeparator = trimmed.replaceAll("[\\s\\-:\\|]", "").isEmpty();
                if (isSeparator) {
                    if (!inTable) {
                        inTable = true;
                    }
                    continue;
                }
                
                if (inList) { html.append("</ul>"); inList = false; }
                if (inOrderedList) { html.append("</ol>"); inOrderedList = false; }
                
                String borderCol = toHexString(ThemeManager.getColors(theme).border);
                
                if (!inTable) {
                    String headerBg = (theme == ThemeManager.AppTheme.DARK) ? "#3a3a42" : ((theme == ThemeManager.AppTheme.HIGH_CONTRAST) ? "#000000" : "#f1f3f5");
                    html.append("<table border='1' cellpadding='4' cellspacing='0' style='border-collapse: collapse; border: 1px solid ")
                        .append(borderCol).append("; margin-top: 6px; margin-bottom: 6px; width: 100%; font-size: 11px;'>");
                    inTable = true;
                    
                    html.append("<tr style='background-color: ").append(headerBg).append(";'>");
                    String[] cells = splitTableRow(trimmed);
                    for (String cell : cells) {
                        html.append("<th align='left' style='border: 1px solid ").append(borderCol).append("; padding: 4px;'><b>")
                            .append(formatInlineMarkdown(cell, codeBg, codeColor))
                            .append("</b></th>");
                    }
                    html.append("</tr>");
                } else {
                    html.append("<tr>");
                    String[] cells = splitTableRow(trimmed);
                    for (String cell : cells) {
                        html.append("<td style='border: 1px solid ").append(borderCol).append("; padding: 4px;'>")
                            .append(formatInlineMarkdown(cell, codeBg, codeColor))
                            .append("</td>");
                    }
                    html.append("</tr>");
                }
                continue;
            } else {
                if (inTable) {
                    html.append("</table>");
                    inTable = false;
                }
            }
            
            boolean isBullet = trimmed.startsWith("- ") || trimmed.startsWith("* ");
            boolean isNumbered = trimmed.matches("^\\d+\\.\\s.*");
            
            if (isBullet) {
                if (!inList) {
                    if (inOrderedList) {
                        html.append("</ol>");
                        inOrderedList = false;
                    }
                    html.append("<ul style='margin-top: 2px; margin-bottom: 2px; padding-left: 20px;'>");
                    inList = true;
                }
                String content = trimmed.substring(2);
                html.append("<li style='margin-bottom: 2px;'>").append(formatInlineMarkdown(content, codeBg, codeColor)).append("</li>");
                continue;
            } else if (isNumbered) {
                if (!inOrderedList) {
                    if (inList) {
                        html.append("</ul>");
                        inList = false;
                    }
                    html.append("<ol style='margin-top: 2px; margin-bottom: 2px; padding-left: 20px;'>");
                    inOrderedList = true;
                }
                int dotIdx = trimmed.indexOf('.');
                String content = trimmed.substring(dotIdx + 1).trim();
                html.append("<li style='margin-bottom: 2px;'>").append(formatInlineMarkdown(content, codeBg, codeColor)).append("</li>");
                continue;
            } else {
                if (inList) {
                    html.append("</ul>");
                    inList = false;
                }
                if (inOrderedList) {
                    html.append("</ol>");
                    inOrderedList = false;
                }
            }
            
            if (trimmed.startsWith("### ")) {
                html.append("<div style='font-size: 13px; font-weight: bold; margin-top: 8px; margin-bottom: 4px;'>")
                    .append(formatInlineMarkdown(trimmed.substring(4), codeBg, codeColor))
                    .append("</div>");
            } else if (trimmed.startsWith("## ")) {
                html.append("<div style='font-size: 14px; font-weight: bold; margin-top: 10px; margin-bottom: 4px;'>")
                    .append(formatInlineMarkdown(trimmed.substring(3), codeBg, codeColor))
                    .append("</div>");
            } else if (trimmed.startsWith("# ")) {
                html.append("<div style='font-size: 16px; font-weight: bold; margin-top: 12px; margin-bottom: 6px;'>")
                    .append(formatInlineMarkdown(trimmed.substring(2), codeBg, codeColor))
                    .append("</div>");
            } else if (trimmed.isEmpty()) {
                html.append("<div style='height: 4px;'></div>");
            } else {
                html.append("<div style='margin-bottom: 4px;'>")
                    .append(formatInlineMarkdown(line, codeBg, codeColor))
                    .append("</div>");
            }
        }
        
        if (inList) {
            html.append("</ul>");
        }
        if (inOrderedList) {
            html.append("</ol>");
        }
        if (inCodeBlock) {
            html.append("</div>");
        }
        if (inTable) {
            html.append("</table>");
        }
        
        return html.toString();
    }

    private String[] splitTableRow(String row) {
        if (row.startsWith("|")) {
            row = row.substring(1);
        }
        if (row.endsWith("|")) {
            row = row.substring(0, row.length() - 1);
        }
        String[] parts = row.split("\\|");
        for (int i = 0; i < parts.length; i++) {
            parts[i] = parts[i].trim();
        }
        return parts;
    }

    private String formatInlineMarkdown(String text, String codeBg, String codeColor) {
        String escaped = escapeHtml(text);
        
        // Restore <br> tags so they render as actual line breaks!
        escaped = escaped.replaceAll("(?i)&lt;br\\s*/?&gt;", "<br>");
        // Unescape escaped pipes used in markdown table cells
        escaped = escaped.replace("\\|", "|");
        
        escaped = escaped.replaceAll("\\*\\*(.*?)\\*\\*", "<b>$1</b>");
        escaped = escaped.replaceAll("`(.*?)`", "<font face='monospace' color='" + codeColor + "' style='background-color: " + codeBg + ";'> $1 </font>");
        return escaped;
    }

    private void saveChatHistory() {
        java.nio.file.Path file = java.nio.file.Paths.get(System.getProperty("user.home"), ".timelogger_chat_history");
        try {
            List<String> lines = new ArrayList<>();
            for (ChatTurn turn : aiChatHistoryList) {
                String encodedText = java.util.Base64.getEncoder().encodeToString(turn.text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                lines.add(turn.role + ":" + encodedText);
            }
            java.nio.file.Files.write(file, lines, java.nio.charset.StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING);
        } catch (java.io.IOException e) {
            e.printStackTrace();
        }
    }

    private List<ChatTurn> loadChatHistory() {
        List<ChatTurn> history = new ArrayList<>();
        java.nio.file.Path file = java.nio.file.Paths.get(System.getProperty("user.home"), ".timelogger_chat_history");
        try {
            if (!java.nio.file.Files.exists(file)) {
                return history;
            }
            List<String> lines = java.nio.file.Files.readAllLines(file, java.nio.charset.StandardCharsets.UTF_8);
            for (String line : lines) {
                int colonIdx = line.indexOf(':');
                if (colonIdx != -1) {
                    String role = line.substring(0, colonIdx);
                    String encodedText = line.substring(colonIdx + 1);
                    byte[] decodedBytes = java.util.Base64.getDecoder().decode(encodedText);
                    String text = new String(decodedBytes, java.nio.charset.StandardCharsets.UTF_8);
                    if ("assistant".equals(role)) {
                        text = text.replaceAll("(?i)\\b(\\w+n)['\u2019](?:s|re|or)\\b", "$1't");
                    }
                    history.add(new ChatTurn(role, text));
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return history;
    }

    private void refreshQuestionTopicsDropdown() {
        String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
        if (qType == null) {
            qType = "DPP Questions";
        }
        String subject = (String) stopwatchSubjectCombo.getSelectedItem();
        if (subject == null) {
            subject = "";
        }
        List<String> topics = storageService.loadQuestionTopics(qType, subject);
        
        // Remove selection listener temporarily to avoid trigger during model set
        java.awt.event.ActionListener[] listeners = stopwatchQuestionDescCombo.getActionListeners();
        for (java.awt.event.ActionListener l : listeners) {
            stopwatchQuestionDescCombo.removeActionListener(l);
        }
        
        stopwatchQuestionDescCombo.removeAllItems();
        for (String topic : topics) {
            stopwatchQuestionDescCombo.addItem(topic);
        }
        stopwatchQuestionDescCombo.addItem("[Add Custom...]");
        stopwatchQuestionDescCombo.setSelectedIndex(-1);
        
        // Re-add selection listeners
        for (java.awt.event.ActionListener l : listeners) {
            stopwatchQuestionDescCombo.addActionListener(l);
        }
    }

    private void saveCurrentQuestionTopics() {
        String qType = (String) stopwatchQuestionTypeCombo.getSelectedItem();
        if (qType == null) return;
        String subject = (String) stopwatchSubjectCombo.getSelectedItem();
        if (subject == null) return;
        List<String> topics = new ArrayList<>();
        for (int i = 0; i < stopwatchQuestionDescCombo.getItemCount(); i++) {
            String item = stopwatchQuestionDescCombo.getItemAt(i);
            if (item != null && !"[Add Custom...]".equals(item)) {
                topics.add(item);
            }
        }
        storageService.saveQuestionTopics(qType, subject, topics);
    }

    private void revertQuestionDescSelection(String val) {
        if (val == null) {
            stopwatchQuestionDescCombo.setSelectedIndex(-1);
        } else {
            stopwatchQuestionDescCombo.setSelectedItem(val);
        }
    }

    public void selectOrAddQuestionDesc(String desc) {
        if (desc == null || desc.trim().isEmpty()) {
            stopwatchQuestionDescCombo.setSelectedIndex(-1);
            return;
        }
        desc = desc.trim();
        boolean found = false;
        for (int i = 0; i < stopwatchQuestionDescCombo.getItemCount(); i++) {
            if (desc.equalsIgnoreCase(stopwatchQuestionDescCombo.getItemAt(i))) {
                stopwatchQuestionDescCombo.setSelectedIndex(i);
                found = true;
                break;
            }
        }
        if (!found) {
            int count = stopwatchQuestionDescCombo.getItemCount();
            if (count > 0) {
                stopwatchQuestionDescCombo.insertItemAt(desc, count - 1);
                stopwatchQuestionDescCombo.setSelectedItem(desc);
                saveCurrentQuestionTopics();
            } else {
                stopwatchQuestionDescCombo.addItem(desc);
                stopwatchQuestionDescCombo.setSelectedItem(desc);
            }
        }
    }

    private void refreshRevisionTopicsDropdown() {
        String subject = (String) stopwatchSubjectCombo.getSelectedItem();
        if (subject == null) {
            subject = "";
        }
        List<String> topics = storageService.loadRevisionTopics(subject);

        // Remove selection listener temporarily to avoid trigger during model set
        java.awt.event.ActionListener[] listeners = stopwatchRevisionTopicCombo.getActionListeners();
        for (java.awt.event.ActionListener l : listeners) {
            stopwatchRevisionTopicCombo.removeActionListener(l);
        }

        stopwatchRevisionTopicCombo.removeAllItems();
        for (String topic : topics) {
            stopwatchRevisionTopicCombo.addItem(topic);
        }
        stopwatchRevisionTopicCombo.addItem("[Add Custom...]");
        stopwatchRevisionTopicCombo.setSelectedIndex(-1);

        // Re-add selection listeners
        for (java.awt.event.ActionListener l : listeners) {
            stopwatchRevisionTopicCombo.addActionListener(l);
        }
    }

    private void saveCurrentRevisionTopics() {
        String subject = (String) stopwatchSubjectCombo.getSelectedItem();
        if (subject == null) return;
        List<String> topics = new ArrayList<>();
        for (int i = 0; i < stopwatchRevisionTopicCombo.getItemCount(); i++) {
            String item = stopwatchRevisionTopicCombo.getItemAt(i);
            if (item != null && !"[Add Custom...]".equals(item)) {
                topics.add(item);
            }
        }
        storageService.saveRevisionTopics(subject, topics);
    }

    private void revertRevisionTopicSelection(String val) {
        if (val == null) {
            stopwatchRevisionTopicCombo.setSelectedIndex(-1);
        } else {
            stopwatchRevisionTopicCombo.setSelectedItem(val);
        }
    }

    public void selectOrAddRevisionTopic(String topic) {
        if (topic == null || topic.trim().isEmpty()) {
            stopwatchRevisionTopicCombo.setSelectedIndex(-1);
            return;
        }
        topic = topic.trim();
        boolean found = false;
        for (int i = 0; i < stopwatchRevisionTopicCombo.getItemCount(); i++) {
            if (topic.equalsIgnoreCase(stopwatchRevisionTopicCombo.getItemAt(i))) {
                stopwatchRevisionTopicCombo.setSelectedIndex(i);
                found = true;
                break;
            }
        }
        if (!found) {
            int count = stopwatchRevisionTopicCombo.getItemCount();
            if (count > 0) {
                stopwatchRevisionTopicCombo.insertItemAt(topic, count - 1);
                stopwatchRevisionTopicCombo.setSelectedItem(topic);
                saveCurrentRevisionTopics();
            } else {
                stopwatchRevisionTopicCombo.addItem(topic);
                stopwatchRevisionTopicCombo.setSelectedItem(topic);
            }
        }
    }

    // Calculator is always accessible; these flags track visibility state across tab switches and minimize
    private boolean calcWasVisibleBeforeTabSwitch = false;
    private boolean calcWasVisibleBeforeMinimize = false;

    private static class CalculatorIcon implements javax.swing.Icon {
        @Override
        public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(c.getForeground());
            g2.drawRoundRect(x, y, 12, 14, 2, 2);
            g2.fillRect(x + 2, y + 2, 8, 3);
            
            g2.fillRect(x + 2, y + 7, 2, 2);
            g2.fillRect(x + 5, y + 7, 2, 2);
            g2.fillRect(x + 8, y + 7, 2, 2);
            g2.fillRect(x + 2, y + 10, 2, 2);
            g2.fillRect(x + 5, y + 10, 2, 2);
            g2.fillRect(x + 8, y + 10, 2, 2);
            g2.dispose();
        }

        @Override
        public int getIconWidth() { return 13; }
        @Override
        public int getIconHeight() { return 15; }
    }

    private static class TargetBullseyeIcon implements javax.swing.Icon {
        private final Color ringColor;

        public TargetBullseyeIcon(Color ringColor) {
            this.ringColor = ringColor;
        }

        @Override
        public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);

            Color base = (ringColor != null) ? ringColor : c.getForeground();
            int cx = x + 7;
            int cy = y + 7;

            // Outer ring
            g2.setColor(base);
            g2.setStroke(new java.awt.BasicStroke(1.5f));
            g2.drawOval(cx - 6, cy - 6, 12, 12);

            // Inner ring
            g2.drawOval(cx - 3, cy - 3, 6, 6);

            // Center bullseye dot
            g2.fillOval(cx - 1, cy - 1, 2, 2);

            g2.dispose();
        }

        @Override
        public int getIconWidth() { return 16; }
        @Override
        public int getIconHeight() { return 16; }
    }

    /**
     * Sleek iOS/Fluent-style segmented pill switcher for Digital vs Analog stopwatch.
     */
    private static class SegmentedStyleSwitch extends JPanel {
        private boolean isAnalog = false;
        private java.util.function.Consumer<Boolean> onToggle;

        public SegmentedStyleSwitch(java.util.function.Consumer<Boolean> onToggle) {
            this.onToggle = onToggle;
            setOpaque(false);
            setPreferredSize(new Dimension(200, 32));
            setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    int w = getWidth();
                    boolean clickedAnalog = (e.getX() >= w / 2);
                    if (clickedAnalog != isAnalog) {
                        isAnalog = clickedAnalog;
                        repaint();
                        if (SegmentedStyleSwitch.this.onToggle != null) {
                            SegmentedStyleSwitch.this.onToggle.accept(isAnalog);
                        }
                    }
                }
            });
        }

        public void setAnalog(boolean analog) {
            if (this.isAnalog != analog) {
                this.isAnalog = analog;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();
            int r = h;

            ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
            boolean isDark = (ThemeManager.loadTheme() == ThemeManager.AppTheme.DARK 
                           || ThemeManager.loadTheme() == ThemeManager.AppTheme.HIGH_CONTRAST);

            // Capsule background
            Color trackBg = isDark ? new Color(45, 48, 54) : new Color(236, 238, 242);
            g2.setColor(trackBg);
            g2.fillRoundRect(0, 0, w, h, r, r);

            // Subtle border
            g2.setColor(isDark ? new Color(65, 70, 78) : new Color(218, 222, 228));
            g2.setStroke(new BasicStroke(1.0f));
            g2.drawRoundRect(0, 0, w - 1, h - 1, r, r);

            // Active pill thumb
            int thumbW = (w - 6) / 2;
            int thumbH = h - 6;
            int thumbX = isAnalog ? (w / 2) : 3;
            int thumbY = 3;

            Color thumbBg = colors.accent;
            g2.setColor(thumbBg);
            g2.fillRoundRect(thumbX, thumbY, thumbW, thumbH, thumbH, thumbH);

            // Labels
            Font f = new Font("Segoe UI", Font.BOLD, 12);
            g2.setFont(f);
            FontMetrics fm = g2.getFontMetrics();

            String leftText = "Digital";
            String rightText = "Analog";

            int leftTw = fm.stringWidth(leftText);
            int rightTw = fm.stringWidth(rightText);
            int textY = (h + fm.getAscent() - fm.getDescent()) / 2;

            // Left text color
            g2.setColor(!isAnalog ? Color.WHITE : (isDark ? new Color(180, 185, 195) : new Color(100, 105, 115)));
            g2.drawString(leftText, (w / 4) - (leftTw / 2), textY);

            // Right text color
            g2.setColor(isAnalog ? Color.WHITE : (isDark ? new Color(180, 185, 195) : new Color(100, 105, 115)));
            g2.drawString(rightText, (3 * w / 4) - (rightTw / 2), textY);

            g2.dispose();
        }
    }
}

