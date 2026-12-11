package com.timelogger;

import com.timelogger.calculator.CalculatorKey;
import com.timelogger.calculator.CalculatorState;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.util.EnumMap;
import java.util.Map;

/**
 * GATE CBT Virtual Scientific Calculator dialog.
 * UI is a pure projection of {@link CalculatorState}; all mathematics and state transitions
 * are handled deterministically without reading UI text fields or using keyboard input.
 */
public class ScientificCalculator extends JDialog {
    private final CalculatorState state = new CalculatorState();
    private final Map<CalculatorKey, JButton> keyButtons = new EnumMap<>(CalculatorKey.class);

    private final JTextField historyField;
    private final JTextField displayField;
    private final JLabel memoryIndicatorLabel;
    private final JRadioButton degRadio;
    private final JRadioButton radRadio;

    private int posX = 0;
    private int posY = 0;

    public ScientificCalculator(Frame owner) {
        super(owner, "Scientific Calculator", false);
        setUndecorated(true);
        setSize(820, 540);
        setLocationRelativeTo(owner);

        // Root panel with border
        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBorder(BorderFactory.createLineBorder(new Color(120, 120, 120), 2));
        rootPanel.setBackground(new Color(230, 230, 230));

        // 1. Custom Title Bar
        JPanel titleBar = new JPanel(new BorderLayout());
        titleBar.setBackground(new Color(43, 130, 217));
        titleBar.setPreferredSize(new Dimension(getWidth(), 42));

        JLabel titleLabel = new JLabel("  Scientific Calculator");
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 15));
        titleLabel.setForeground(Color.WHITE);
        titleBar.add(titleLabel, BorderLayout.WEST);

        JPanel titleControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        titleControls.setOpaque(false);

        JButton helpBtn = new JButton("Help");
        helpBtn.setFont(new Font("SansSerif", Font.BOLD, 12));
        helpBtn.setForeground(Color.WHITE);
        helpBtn.setBackground(new Color(75, 163, 227));
        helpBtn.setFocusPainted(false);
        helpBtn.setFocusable(false);
        helpBtn.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        helpBtn.addActionListener(e -> showHelpDialog());
        titleControls.add(helpBtn);

        // Minimize Button (hides only the calculator dialog without minimizing TimeLogger)
        JLabel minBtn = new JLabel("—", SwingConstants.CENTER);
        minBtn.setFont(new Font("SansSerif", Font.BOLD, 16));
        minBtn.setForeground(Color.WHITE);
        minBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        minBtn.setToolTipText("Minimize Calculator");
        minBtn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                setVisible(false);
            }
        });
        titleControls.add(minBtn);

        // Close Button
        JLabel closeBtn = new JLabel("✕", SwingConstants.CENTER);
        closeBtn.setFont(new Font("SansSerif", Font.BOLD, 16));
        closeBtn.setForeground(Color.WHITE);
        closeBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        closeBtn.setToolTipText("Close Calculator");
        closeBtn.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                setVisible(false);
            }
        });
        titleControls.add(closeBtn);

        titleBar.add(titleControls, BorderLayout.EAST);

        // Draggable window behaviour
        titleBar.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                posX = e.getX();
                posY = e.getY();
            }
        });
        titleBar.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                setLocation(e.getXOnScreen() - posX, e.getYOnScreen() - posY);
            }
        });

        rootPanel.add(titleBar, BorderLayout.NORTH);

        // 2. Dual right-aligned display area + Memory indicator ("M")
        JPanel displayPanel = new JPanel(new GridLayout(2, 1, 4, 4));
        displayPanel.setBackground(new Color(230, 230, 230));
        displayPanel.setBorder(new EmptyBorder(10, 10, 10, 10));

        historyField = new JTextField();
        historyField.setEditable(false);
        historyField.setFocusable(false);
        historyField.setTransferHandler(null);
        historyField.setHorizontalAlignment(JTextField.RIGHT);
        historyField.setFont(new Font("Monospaced", Font.PLAIN, 18));
        historyField.setBackground(Color.WHITE);
        historyField.setForeground(new Color(55, 55, 55));
        historyField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(Color.GRAY),
            BorderFactory.createEmptyBorder(4, 8, 4, 8)
        ));
        displayPanel.add(historyField);

        JPanel lowerDisplayRow = new JPanel(new BorderLayout(0, 0));
        lowerDisplayRow.setBackground(Color.WHITE);
        lowerDisplayRow.setBorder(BorderFactory.createLineBorder(Color.GRAY));

        memoryIndicatorLabel = new JLabel(" ", SwingConstants.CENTER);
        memoryIndicatorLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        memoryIndicatorLabel.setForeground(new Color(0, 103, 198));
        memoryIndicatorLabel.setPreferredSize(new Dimension(26, 36));
        lowerDisplayRow.add(memoryIndicatorLabel, BorderLayout.WEST);

        displayField = new JTextField("0");
        displayField.setEditable(false);
        displayField.setFocusable(false);
        displayField.setTransferHandler(null);
        displayField.setHorizontalAlignment(JTextField.RIGHT);
        displayField.setFont(new Font("Monospaced", Font.BOLD, 28));
        displayField.setBackground(Color.WHITE);
        displayField.setForeground(new Color(20, 20, 20));
        displayField.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 8));
        lowerDisplayRow.add(displayField, BorderLayout.CENTER);
        displayPanel.add(lowerDisplayRow);

        // Strict GATE mouse-only interaction: block all keyboard input while this dialog is active
        // without interfering with TimeLogger shortcuts when the calculator is closed/unfocused.
        KeyEventDispatcher gateKeyBlocker = e -> {
            if (ScientificCalculator.this.isVisible() && ScientificCalculator.this.isActive()) {
                e.consume();
                return true;
            }
            return false;
        };
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(gateKeyBlocker);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(gateKeyBlocker);
            }
        });

        // 3. Keypad Grid (6 rows x 11 columns matching official TCS iON GATE layout)
        JPanel buttonsPanel = new JPanel(new GridBagLayout());
        buttonsPanel.setBackground(new Color(230, 230, 230));
        buttonsPanel.setBorder(new EmptyBorder(0, 10, 10, 10));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.BOTH;
        gbc.insets = new Insets(3, 3, 3, 3);
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;

        Color opBg = new Color(240, 240, 240);
        Color redBg = new Color(229, 57, 53);
        Color greenBg = new Color(46, 125, 50);

        // ROW 0: mod, Deg/Rad radio buttons, MC, MR, MS, M+, M-
        gbc.gridy = 0;
        addKeyButton(buttonsPanel, gbc, 0, 1, 1, "mod", opBg, CalculatorKey.MOD);

        JPanel radioPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        radioPanel.setOpaque(false);
        degRadio = new JRadioButton("Deg", true);
        degRadio.setFont(new Font("SansSerif", Font.PLAIN, 12));
        degRadio.setOpaque(false);
        degRadio.setFocusable(false);
        degRadio.addActionListener(e -> press(CalculatorKey.MODE_DEG));

        radRadio = new JRadioButton("Rad", false);
        radRadio.setFont(new Font("SansSerif", Font.PLAIN, 12));
        radRadio.setOpaque(false);
        radRadio.setFocusable(false);
        radRadio.addActionListener(e -> press(CalculatorKey.MODE_RAD));

        ButtonGroup radioGroup = new ButtonGroup();
        radioGroup.add(degRadio);
        radioGroup.add(radRadio);
        radioPanel.add(degRadio);
        radioPanel.add(radRadio);

        gbc.gridx = 1;
        gbc.gridwidth = 4;
        gbc.gridheight = 1;
        buttonsPanel.add(radioPanel, gbc);

        addKeyButton(buttonsPanel, gbc, 5, 1, 1, "MC", opBg, CalculatorKey.MC);
        addKeyButton(buttonsPanel, gbc, 6, 1, 1, "MR", opBg, CalculatorKey.MR);
        addKeyButton(buttonsPanel, gbc, 7, 1, 1, "MS", opBg, CalculatorKey.MS);
        addKeyButton(buttonsPanel, gbc, 8, 1, 1, "M+", opBg, CalculatorKey.M_PLUS);
        addKeyButton(buttonsPanel, gbc, 9, 1, 1, "M-", opBg, CalculatorKey.M_MINUS);

        // ROW 1: sinh, cosh, tanh, Exp, (, ), <- (red, 2 cols), C (red), +/- (red), √
        gbc.gridy = 1;
        addKeyButton(buttonsPanel, gbc, 0, 1, 1, "sinh", opBg, CalculatorKey.SINH);
        addKeyButton(buttonsPanel, gbc, 1, 1, 1, "cosh", opBg, CalculatorKey.COSH);
        addKeyButton(buttonsPanel, gbc, 2, 1, 1, "tanh", opBg, CalculatorKey.TANH);
        addKeyButton(buttonsPanel, gbc, 3, 1, 1, "Exp", opBg, CalculatorKey.EXP_SCI);
        addKeyButton(buttonsPanel, gbc, 4, 1, 1, "(", opBg, CalculatorKey.OPEN_PAREN);
        addKeyButton(buttonsPanel, gbc, 5, 1, 1, ")", opBg, CalculatorKey.CLOSE_PAREN);
        addKeyButton(buttonsPanel, gbc, 6, 2, 1, "←", redBg, CalculatorKey.BACKSPACE);
        addKeyButton(buttonsPanel, gbc, 8, 1, 1, "C", redBg, CalculatorKey.CLEAR);
        addKeyButton(buttonsPanel, gbc, 9, 1, 1, "+/-", redBg, CalculatorKey.NEGATE);
        addKeyButton(buttonsPanel, gbc, 10, 1, 1, "√", opBg, CalculatorKey.SQRT);

        // ROW 2: sinh⁻¹, cosh⁻¹, tanh⁻¹, log₂x, ln, log, 7, 8, 9, /, %
        gbc.gridy = 2;
        addKeyButton(buttonsPanel, gbc, 0, 1, 1, "sinh⁻¹", opBg, CalculatorKey.ASINH);
        addKeyButton(buttonsPanel, gbc, 1, 1, 1, "cosh⁻¹", opBg, CalculatorKey.ACOSH);
        addKeyButton(buttonsPanel, gbc, 2, 1, 1, "tanh⁻¹", opBg, CalculatorKey.ATANH);
        addKeyButton(buttonsPanel, gbc, 3, 1, 1, "log₂x", opBg, CalculatorKey.LOG2);
        addKeyButton(buttonsPanel, gbc, 4, 1, 1, "ln", opBg, CalculatorKey.LN);
        addKeyButton(buttonsPanel, gbc, 5, 1, 1, "log", opBg, CalculatorKey.LOG10);
        addKeyButton(buttonsPanel, gbc, 6, 1, 1, "7", Color.WHITE, CalculatorKey.DIGIT_7);
        addKeyButton(buttonsPanel, gbc, 7, 1, 1, "8", Color.WHITE, CalculatorKey.DIGIT_8);
        addKeyButton(buttonsPanel, gbc, 8, 1, 1, "9", Color.WHITE, CalculatorKey.DIGIT_9);
        addKeyButton(buttonsPanel, gbc, 9, 1, 1, "/", opBg, CalculatorKey.DIVIDE);
        addKeyButton(buttonsPanel, gbc, 10, 1, 1, "%", opBg, CalculatorKey.PERCENT);

        // ROW 3: π, e, n!, logʸx, eˣ, 10ˣ, 4, 5, 6, *, 1/x
        gbc.gridy = 3;
        addKeyButton(buttonsPanel, gbc, 0, 1, 1, "π", opBg, CalculatorKey.PI);
        addKeyButton(buttonsPanel, gbc, 1, 1, 1, "e", opBg, CalculatorKey.E);
        addKeyButton(buttonsPanel, gbc, 2, 1, 1, "n!", opBg, CalculatorKey.FACTORIAL);
        addKeyButton(buttonsPanel, gbc, 3, 1, 1, "logʸx", opBg, CalculatorKey.LOG_BASE);
        addKeyButton(buttonsPanel, gbc, 4, 1, 1, "eˣ", opBg, CalculatorKey.EXP_E);
        addKeyButton(buttonsPanel, gbc, 5, 1, 1, "10ˣ", opBg, CalculatorKey.POW10);
        addKeyButton(buttonsPanel, gbc, 6, 1, 1, "4", Color.WHITE, CalculatorKey.DIGIT_4);
        addKeyButton(buttonsPanel, gbc, 7, 1, 1, "5", Color.WHITE, CalculatorKey.DIGIT_5);
        addKeyButton(buttonsPanel, gbc, 8, 1, 1, "6", Color.WHITE, CalculatorKey.DIGIT_6);
        addKeyButton(buttonsPanel, gbc, 9, 1, 1, "*", opBg, CalculatorKey.MULTIPLY);
        addKeyButton(buttonsPanel, gbc, 10, 1, 1, "1/x", opBg, CalculatorKey.RECIPROCAL);

        // ROW 4: sin, cos, tan, xʸ, x³, x², 1, 2, 3, -, = (2 rows tall)
        gbc.gridy = 4;
        addKeyButton(buttonsPanel, gbc, 0, 1, 1, "sin", opBg, CalculatorKey.SIN);
        addKeyButton(buttonsPanel, gbc, 1, 1, 1, "cos", opBg, CalculatorKey.COS);
        addKeyButton(buttonsPanel, gbc, 2, 1, 1, "tan", opBg, CalculatorKey.TAN);
        addKeyButton(buttonsPanel, gbc, 3, 1, 1, "xʸ", opBg, CalculatorKey.POWER);
        addKeyButton(buttonsPanel, gbc, 4, 1, 1, "x³", opBg, CalculatorKey.CUBE);
        addKeyButton(buttonsPanel, gbc, 5, 1, 1, "x²", opBg, CalculatorKey.SQUARE);
        addKeyButton(buttonsPanel, gbc, 6, 1, 1, "1", Color.WHITE, CalculatorKey.DIGIT_1);
        addKeyButton(buttonsPanel, gbc, 7, 1, 1, "2", Color.WHITE, CalculatorKey.DIGIT_2);
        addKeyButton(buttonsPanel, gbc, 8, 1, 1, "3", Color.WHITE, CalculatorKey.DIGIT_3);
        addKeyButton(buttonsPanel, gbc, 9, 1, 1, "-", opBg, CalculatorKey.SUBTRACT);

        JButton eqBtn = addKeyButton(buttonsPanel, gbc, 10, 1, 2, "=", greenBg, CalculatorKey.EQUALS);
        eqBtn.setFont(new Font("SansSerif", Font.BOLD, 26));

        // ROW 5: sin⁻¹, cos⁻¹, tan⁻¹, ʸ√x, ³√, |x|, 0 (2 cols), ., +
        gbc.gridy = 5;
        addKeyButton(buttonsPanel, gbc, 0, 1, 1, "sin⁻¹", opBg, CalculatorKey.ASIN);
        addKeyButton(buttonsPanel, gbc, 1, 1, 1, "cos⁻¹", opBg, CalculatorKey.ACOS);
        addKeyButton(buttonsPanel, gbc, 2, 1, 1, "tan⁻¹", opBg, CalculatorKey.ATAN);
        addKeyButton(buttonsPanel, gbc, 3, 1, 1, "ʸ√x", opBg, CalculatorKey.YROOT);
        addKeyButton(buttonsPanel, gbc, 4, 1, 1, "³√", opBg, CalculatorKey.CBRT);
        addKeyButton(buttonsPanel, gbc, 5, 1, 1, "|x|", opBg, CalculatorKey.ABS);
        addKeyButton(buttonsPanel, gbc, 6, 2, 1, "0", Color.WHITE, CalculatorKey.DIGIT_0);
        addKeyButton(buttonsPanel, gbc, 8, 1, 1, ".", Color.WHITE, CalculatorKey.DECIMAL);
        addKeyButton(buttonsPanel, gbc, 9, 1, 1, "+", opBg, CalculatorKey.ADD);

        JPanel contentPanel = new JPanel(new BorderLayout());
        contentPanel.setOpaque(false);
        contentPanel.add(displayPanel, BorderLayout.NORTH);
        contentPanel.add(buttonsPanel, BorderLayout.CENTER);
        rootPanel.add(contentPanel, BorderLayout.CENTER);

        setContentPane(rootPanel);
        syncView();
    }

    public void press(CalculatorKey key) {
        state.press(key);
        syncView();
    }

    public CalculatorState getCalculatorState() {
        return state;
    }

    public JButton getButtonForKey(CalculatorKey key) {
        return keyButtons.get(key);
    }

    public String getHistoryDisplayText() {
        return historyField.getText();
    }

    public String getMainDisplayText() {
        return displayField.getText();
    }

    public String getMemoryIndicatorText() {
        return memoryIndicatorLabel.getText();
    }

    private void syncView() {
        historyField.setText(state.getUpperDisplay());
        displayField.setText(state.getLowerDisplay());
        memoryIndicatorLabel.setText(state.hasMemory() ? "M" : " ");
        degRadio.setSelected(state.getAngleMode() == CalculatorState.AngleMode.DEG);
        radRadio.setSelected(state.getAngleMode() == CalculatorState.AngleMode.RAD);
    }

    private JButton addKeyButton(JPanel panel, GridBagConstraints gbc, int gridx, int gridwidth, int gridheight,
                                 String label, Color bg, CalculatorKey key) {
        JButton btn = createStyledButton(label, bg);
        btn.addActionListener(e -> press(key));
        gbc.gridx = gridx;
        gbc.gridwidth = gridwidth;
        gbc.gridheight = gridheight;
        panel.add(btn, gbc);
        keyButtons.put(key, btn);
        return btn;
    }

    private JButton createStyledButton(String text, Color bg) {
        JButton btn = new JButton(text) {
            private boolean isHovered = false;
            {
                addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseEntered(MouseEvent e) {
                        isHovered = true;
                        repaint();
                    }

                    @Override
                    public void mouseExited(MouseEvent e) {
                        isHovered = false;
                        repaint();
                    }
                });
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                Color drawBg = bg;
                if (getModel().isPressed()) {
                    drawBg = getDarkerColor(bg);
                } else if (isHovered) {
                    drawBg = getHoverColor(bg);
                }

                g2.setColor(drawBg);
                g2.fillRect(0, 0, getWidth(), getHeight());

                g2.setColor(new Color(180, 180, 180));
                g2.drawRect(0, 0, getWidth() - 1, getHeight() - 1);

                g2.dispose();
                super.paintComponent(g);
            }
        };
        btn.setContentAreaFilled(false);
        btn.setFocusPainted(false);
        btn.setFocusable(false);
        int fontSize = 20;
        if (text.length() > 4) {
            fontSize = 13;
        } else if (text.length() == 4) {
            fontSize = 15;
        } else if (text.length() == 3) {
            fontSize = 17;
        }
        btn.setFont(new Font("SansSerif", Font.BOLD, fontSize));

        if (bg.getRed() > 200 && bg.getGreen() < 100) {
            btn.setForeground(Color.WHITE);
        } else if (bg.getGreen() > 100 && bg.getRed() < 100) {
            btn.setForeground(Color.WHITE);
        } else if (bg.getBlue() > 200 && bg.getRed() < 100) {
            btn.setForeground(Color.WHITE);
        } else {
            btn.setForeground(new Color(33, 33, 33));
        }

        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    private Color getHoverColor(Color c) {
        return new Color(
            Math.max(0, c.getRed() - 15),
            Math.max(0, c.getGreen() - 15),
            Math.max(0, c.getBlue() - 15)
        );
    }

    private Color getDarkerColor(Color c) {
        return new Color(
            Math.max(0, c.getRed() - 30),
            Math.max(0, c.getGreen() - 30),
            Math.max(0, c.getBlue() - 30)
        );
    }

    private void showHelpDialog() {
        String msg = "GATE Virtual Calculator Instructions:\n\n" +
                     "• Postfix Unary Functions:\n" +
                     "  Enter the number first, then click the function key (e.g., 30 → sin, 16 → √).\n\n" +
                     "• Binary Operations:\n" +
                     "  - Percentage (%): a % b computes a × b / 100 (e.g., 200 → % → 10 → = → 20).\n" +
                     "  - Modulus (mod): a mod b computes remainder (e.g., 17 → mod → 5 → = → 2).\n" +
                     "  - Arbitrary Root (ʸ√x): x → ʸ√x → y → = (e.g., 8 → ʸ√x → 3 → = → 2).\n" +
                     "  - Arbitrary Log (logʸx): x → logʸx → y → = (e.g., 8 → logʸx → 2 → = → 3).\n" +
                     "  - Scientific Exponent (Exp): 1.5 → Exp → 3 → = → 1500 (use +/- for negative exponent).\n\n" +
                     "• Memory & Angle Mode:\n" +
                     "  MC, MR, MS, M+, M- manage memory (indicated by 'M').\n" +
                     "  Default angle mode is Deg (switchable to Rad).\n\n" +
                     "• Errors & Restrictions:\n" +
                     "  Invalid inputs display a controlled error; press [C] to reset.\n" +
                     "  Keyboard input is disabled (mouse-only, matching GATE CBT mode).";
        JOptionPane.showMessageDialog(this, msg, "GATE Calculator Help", JOptionPane.INFORMATION_MESSAGE);
    }
}
