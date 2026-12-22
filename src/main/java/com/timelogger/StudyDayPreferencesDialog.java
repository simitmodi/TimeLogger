package com.timelogger;

import com.timelogger.studyday.StudyDayMode;
import com.timelogger.studyday.StudyDayPreferences;
import com.timelogger.studyday.StudyDayService;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.time.LocalTime;

/**
 * Themed Swing dialog for configuring Adaptive Study Day preferences
 * and optional first-run onboarding.
 */
public class StudyDayPreferencesDialog extends JDialog {
    private final StudyDayPreferences initialPrefs;
    private StudyDayPreferences resultPrefs = null;

    private final JRadioButton calendarRadio = new JRadioButton("Calendar Day (00:00)");
    private final JRadioButton adaptiveRadio = new JRadioButton("Adaptive (Sleep Midpoint)");
    private final JRadioButton customRadio = new JRadioButton("Custom Boundary");

    private final JSpinner bedHourSpinner;
    private final JSpinner bedMinSpinner;
    private final JSpinner wakeHourSpinner;
    private final JSpinner wakeMinSpinner;
    private final JSpinner customHourSpinner;
    private final JSpinner customMinSpinner;

    private final JPanel adaptivePanel = new JPanel(new GridBagLayout());
    private final JPanel customPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
    private final JLabel recommendedLabel = new JLabel("Recommended boundary: 07:00 AM");
    private final JLabel reportingWindowLabel = new JLabel("Your study day: 12:00 AM \u2013 12:00 AM (next day)");
    private final JLabel boundaryNoteLabel = new JLabel("Midnight-to-midnight reporting.");
    private final JLabel validationLabel = new JLabel(" ");
    private final SchedulePreviewPanel previewPanel = new SchedulePreviewPanel();

    public StudyDayPreferencesDialog(JFrame owner, StudyDayPreferences currentPrefs) {
        super(owner, "Study Day Preferences", true);
        this.initialPrefs = currentPrefs != null ? currentPrefs : StudyDayPreferences.defaults();

        bedHourSpinner = new JSpinner(new SpinnerNumberModel(initialPrefs.getBedtime().getHour(), 0, 23, 1));
        bedMinSpinner = new JSpinner(new SpinnerNumberModel(initialPrefs.getBedtime().getMinute(), 0, 59, 5));
        wakeHourSpinner = new JSpinner(new SpinnerNumberModel(initialPrefs.getWakeTime().getHour(), 0, 23, 1));
        wakeMinSpinner = new JSpinner(new SpinnerNumberModel(initialPrefs.getWakeTime().getMinute(), 0, 59, 5));
        customHourSpinner = new JSpinner(new SpinnerNumberModel(initialPrefs.getCustomBoundary().getHour(), 0, 23, 1));
        customMinSpinner = new JSpinner(new SpinnerNumberModel(initialPrefs.getCustomBoundary().getMinute(), 0, 59, 1));

        formatTwoDigitSpinner(bedHourSpinner);
        formatTwoDigitSpinner(bedMinSpinner);
        formatTwoDigitSpinner(wakeHourSpinner);
        formatTwoDigitSpinner(wakeMinSpinner);
        formatTwoDigitSpinner(customHourSpinner);
        formatTwoDigitSpinner(customMinSpinner);

        initUi();
        loadFromPrefs(initialPrefs);
        applyCurrentTheme();

        setSize(560, 560);
        setLocationRelativeTo(owner);
        setResizable(false);
    }

    private void formatTwoDigitSpinner(JSpinner spinner) {
        JSpinner.NumberEditor editor = new JSpinner.NumberEditor(spinner, "00");
        spinner.setEditor(editor);
        spinner.setPreferredSize(new Dimension(54, 28));
    }

    private void initUi() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel top = new JPanel(new GridLayout(2, 1, 4, 4));
        top.setOpaque(false);
        JLabel title = new JLabel("Study Day Preferences");
        title.setFont(new Font("SansSerif", Font.BOLD, 17));
        JLabel subtitle = new JLabel("Associate after-midnight study sessions with your preceding study day.");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 12));
        top.add(title);
        top.add(subtitle);
        root.add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 0, 8, 0);

        ButtonGroup group = new ButtonGroup();
        group.add(calendarRadio);
        group.add(adaptiveRadio);
        group.add(customRadio);

        JPanel modePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        modePanel.setOpaque(false);
        modePanel.add(calendarRadio);
        modePanel.add(adaptiveRadio);
        modePanel.add(customRadio);
        center.add(modePanel, gbc);

        // Adaptive fields
        gbc.gridy++;
        adaptivePanel.setBorder(BorderFactory.createTitledBorder("Sleep Schedule"));
        GridBagConstraints ag = new GridBagConstraints();
        ag.insets = new Insets(4, 6, 4, 6);
        ag.anchor = GridBagConstraints.WEST;

        ag.gridx = 0; ag.gridy = 0;
        adaptivePanel.add(new JLabel("Typical Bedtime:"), ag);
        ag.gridx = 1;
        JPanel bedRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        bedRow.setOpaque(false);
        bedRow.add(bedHourSpinner);
        bedRow.add(new JLabel(":"));
        bedRow.add(bedMinSpinner);
        adaptivePanel.add(bedRow, ag);

        ag.gridx = 2;
        adaptivePanel.add(new JLabel("Typical Wake-up:"), ag);
        ag.gridx = 3;
        JPanel wakeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        wakeRow.setOpaque(false);
        wakeRow.add(wakeHourSpinner);
        wakeRow.add(new JLabel(":"));
        wakeRow.add(wakeMinSpinner);
        adaptivePanel.add(wakeRow, ag);

        ag.gridx = 0; ag.gridy = 1; ag.gridwidth = 4;
        recommendedLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        adaptivePanel.add(recommendedLabel, ag);
        center.add(adaptivePanel, gbc);

        // Custom fields
        gbc.gridy++;
        customPanel.setBorder(BorderFactory.createTitledBorder("Custom Daily Boundary (24h HH:mm)"));
        customPanel.add(new JLabel("Boundary Time:"));
        customPanel.add(customHourSpinner);
        customPanel.add(new JLabel(":"));
        customPanel.add(customMinSpinner);
        center.add(customPanel, gbc);

        // Interactive 24h Schedule Preview
        gbc.gridy++;
        JPanel previewBox = new JPanel(new BorderLayout(6, 6));
        previewBox.setBorder(BorderFactory.createTitledBorder("24-Hour Schedule Preview"));
        reportingWindowLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        boundaryNoteLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        previewBox.add(reportingWindowLabel, BorderLayout.NORTH);
        previewBox.add(previewPanel, BorderLayout.CENTER);
        previewBox.add(boundaryNoteLabel, BorderLayout.SOUTH);
        center.add(previewBox, gbc);

        // Disclosure + validation
        gbc.gridy++;
        JLabel disclosure = new JLabel("<html><i>Changing your study-day boundary recalculates historical analytics, goals and streaks. Your original session records will not be modified.</i></html>");
        disclosure.setFont(new Font("SansSerif", Font.PLAIN, 11));
        center.add(disclosure, gbc);

        gbc.gridy++;
        validationLabel.setForeground(new Color(210, 45, 45));
        validationLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        center.add(validationLabel, gbc);

        root.add(center, BorderLayout.CENTER);

        // Buttons
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btnPanel.setOpaque(false);
        JButton restoreBtn = new JButton("Restore Default");
        JButton cancelBtn = new JButton("Cancel");
        JButton saveBtn = new JButton("Save");
        btnPanel.add(restoreBtn);
        btnPanel.add(cancelBtn);
        btnPanel.add(saveBtn);
        root.add(btnPanel, BorderLayout.SOUTH);

        setContentPane(root);

        // Listeners
        calendarRadio.addActionListener(e -> updatePreviewState());
        adaptiveRadio.addActionListener(e -> updatePreviewState());
        customRadio.addActionListener(e -> updatePreviewState());

        bedHourSpinner.addChangeListener(e -> updatePreviewState());
        bedMinSpinner.addChangeListener(e -> updatePreviewState());
        wakeHourSpinner.addChangeListener(e -> updatePreviewState());
        wakeMinSpinner.addChangeListener(e -> updatePreviewState());
        customHourSpinner.addChangeListener(e -> updatePreviewState());
        customMinSpinner.addChangeListener(e -> updatePreviewState());

        cancelBtn.addActionListener(e -> {
            resultPrefs = null;
            dispose();
        });

        restoreBtn.addActionListener(e -> {
            calendarRadio.setSelected(true);
            updatePreviewState();
        });

        saveBtn.addActionListener(e -> handleSave());
    }

    private void loadFromPrefs(StudyDayPreferences prefs) {
        switch (prefs.getMode()) {
            case ADAPTIVE: adaptiveRadio.setSelected(true); break;
            case CUSTOM: customRadio.setSelected(true); break;
            case CALENDAR:
            default: calendarRadio.setSelected(true); break;
        }
        bedHourSpinner.setValue(prefs.getBedtime().getHour());
        bedMinSpinner.setValue(prefs.getBedtime().getMinute());
        wakeHourSpinner.setValue(prefs.getWakeTime().getHour());
        wakeMinSpinner.setValue(prefs.getWakeTime().getMinute());
        customHourSpinner.setValue(prefs.getCustomBoundary().getHour());
        customMinSpinner.setValue(prefs.getCustomBoundary().getMinute());
        updatePreviewState();
    }

    private StudyDayMode getSelectedMode() {
        if (adaptiveRadio.isSelected()) return StudyDayMode.ADAPTIVE;
        if (customRadio.isSelected()) return StudyDayMode.CUSTOM;
        return StudyDayMode.CALENDAR;
    }

    private LocalTime getBedtime() {
        return LocalTime.of((Integer) bedHourSpinner.getValue(), (Integer) bedMinSpinner.getValue());
    }

    private LocalTime getWakeTime() {
        return LocalTime.of((Integer) wakeHourSpinner.getValue(), (Integer) wakeMinSpinner.getValue());
    }

    private LocalTime getCustomBoundary() {
        return LocalTime.of((Integer) customHourSpinner.getValue(), (Integer) customMinSpinner.getValue());
    }

    private void updatePreviewState() {
        StudyDayMode mode = getSelectedMode();
        adaptivePanel.setVisible(mode == StudyDayMode.ADAPTIVE);
        customPanel.setVisible(mode == StudyDayMode.CUSTOM);

        LocalTime bed = getBedtime();
        LocalTime wake = getWakeTime();
        LocalTime customB = getCustomBoundary();

        LocalTime effective = LocalTime.MIDNIGHT;
        String error = " ";

        if (mode == StudyDayMode.ADAPTIVE) {
            if (bed.equals(wake)) {
                error = "Bedtime and wake-up time cannot be identical in Adaptive mode.";
                recommendedLabel.setText("Recommended boundary: Invalid");
                effective = initialPrefs.getEffectiveBoundary();
            } else {
                LocalTime rec = StudyDayService.recommendBoundary(bed, wake);
                recommendedLabel.setText("Recommended boundary: " + StudyDayService.formatBoundaryAmPm(rec));
                effective = rec;
            }
        } else if (mode == StudyDayMode.CUSTOM) {
            effective = customB;
        } else {
            effective = LocalTime.MIDNIGHT;
        }

        validationLabel.setText(error);
        reportingWindowLabel.setText("Your study day: " + StudyDayService.formatWindowDescription(effective));
        if (effective.equals(LocalTime.MIDNIGHT)) {
            boundaryNoteLabel.setText("Midnight-to-midnight reporting.");
        } else {
            boundaryNoteLabel.setText("Sessions before " + StudyDayService.formatBoundaryAmPm(effective) + " belong to the previous study day.");
        }
        previewPanel.setSchedule(mode == StudyDayMode.ADAPTIVE, bed, wake, effective);
        revalidate();
        repaint();
    }

    private void handleSave() {
        StudyDayMode mode = getSelectedMode();
        LocalTime bed = getBedtime();
        LocalTime wake = getWakeTime();
        LocalTime customB = getCustomBoundary();

        if (mode == StudyDayMode.ADAPTIVE && bed.equals(wake)) {
            JOptionPane.showMessageDialog(this,
                "Bedtime and wake-up time cannot be identical in Adaptive mode.",
                "Invalid Sleep Schedule",
                JOptionPane.WARNING_MESSAGE);
            return;
        }

        StudyDayPreferences candidate = new StudyDayPreferences(
            StudyDayPreferences.CURRENT_VERSION,
            mode,
            bed,
            wake,
            customB,
            true
        );

        if (!candidate.getEffectiveBoundary().equals(initialPrefs.getEffectiveBoundary())) {
            int confirm = JOptionPane.showConfirmDialog(this,
                "Changing your study-day boundary recalculates historical analytics, goals and streaks.\n"
                    + "Your original session records will not be modified.\n\nApply new boundary ("
                    + StudyDayService.formatBoundaryAmPm(candidate.getEffectiveBoundary()) + ")?",
                "Confirm Study Day Change",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.INFORMATION_MESSAGE);
            if (confirm != JOptionPane.YES_OPTION) {
                return;
            }
        }

        this.resultPrefs = candidate;
        dispose();
    }

    public StudyDayPreferences getResultPreferences() {
        return resultPrefs;
    }

    private void applyCurrentTheme() {
        ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());
        ThemeManager.applyTheme(this, colors);
    }

    /**
     * Interactive 24-hour visual bar showing sleep window and study-day boundary.
     */
    private static class SchedulePreviewPanel extends JPanel {
        private boolean showSleep = false;
        private LocalTime bedtime = LocalTime.of(3, 0);
        private LocalTime wakeTime = LocalTime.of(11, 0);
        private LocalTime boundary = LocalTime.MIDNIGHT;

        SchedulePreviewPanel() {
            setPreferredSize(new Dimension(480, 56));
            setOpaque(false);
        }

        void setSchedule(boolean showSleep, LocalTime bedtime, LocalTime wakeTime, LocalTime boundary) {
            this.showSleep = showSleep;
            this.bedtime = bedtime;
            this.wakeTime = wakeTime;
            this.boundary = boundary;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ThemeManager.ThemeColors colors = ThemeManager.getColors(ThemeManager.loadTheme());

            int padL = 14, padR = 14, barY = 8, barH = 18;
            int barW = getWidth() - padL - padR;

            g2.setColor(colors.border);
            g2.fillRoundRect(padL, barY, barW, barH, 8, 8);

            if (showSleep) {
                int bedMin = StudyDayService.toMinutes(bedtime);
                int wakeMin = StudyDayService.toMinutes(wakeTime);
                int dur = (wakeMin - bedMin + 1440) % 1440;
                g2.setColor(new Color(99, 102, 241, 130));
                if (bedMin + dur <= 1440) {
                    int x = padL + (int) ((bedMin / 1440.0) * barW);
                    int w = Math.max(2, (int) ((dur / 1440.0) * barW));
                    g2.fillRect(x, barY, w, barH);
                } else {
                    int firstPart = 1440 - bedMin;
                    int x1 = padL + (int) ((bedMin / 1440.0) * barW);
                    int w1 = Math.max(2, (int) ((firstPart / 1440.0) * barW));
                    g2.fillRect(x1, barY, w1, barH);
                    int secondPart = dur - firstPart;
                    int w2 = Math.max(2, (int) ((secondPart / 1440.0) * barW));
                    g2.fillRect(padL, barY, w2, barH);
                }
            }

            int bMin = StudyDayService.toMinutes(boundary);
            int bx = padL + (int) ((bMin / 1440.0) * barW);
            g2.setColor(colors.accent);
            g2.fillRect(bx - 1, barY - 3, 3, barH + 6);

            g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
            g2.setColor(colors.text);
            for (int h = 0; h <= 24; h += 6) {
                int tx = padL + (int) ((h / 24.0) * barW);
                String lbl = String.format("%02d:00", h);
                int lw = g2.getFontMetrics().stringWidth(lbl);
                int lx = Math.max(2, Math.min(getWidth() - lw - 2, tx - lw / 2));
                g2.drawString(lbl, lx, barY + barH + 16);
            }
            g2.dispose();
        }
    }
}
