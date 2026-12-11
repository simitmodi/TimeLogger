package com.timelogger;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PieChartPanel extends JPanel {
    private final List<String> labels = new ArrayList<>();
    private final List<Long> values = new ArrayList<>();
    private final List<Color> colors = new ArrayList<>();

    private static final Color[] PALETTE = {
        new Color(79, 110, 242),   // Blue
        new Color(235, 87, 87),    // Red
        new Color(46, 204, 113),   // Green
        new Color(241, 196, 15),   // Yellow
        new Color(155, 89, 182),   // Purple
        new Color(230, 126, 34),   // Orange
        new Color(26, 188, 156),   // Teal
        new Color(232, 67, 147),   // Magenta / Pink
        new Color(0, 168, 255),    // Sky Cyan
        new Color(140, 122, 230),  // Indigo
        new Color(120, 224, 143),  // Mint
        new Color(225, 112, 85),   // Coral
        new Color(163, 203, 56),   // Lime
        new Color(181, 52, 113),   // Plum
        new Color(18, 137, 167),   // Deep Ocean
        new Color(131, 149, 167)   // Cool Gray-Blue
    };

    private static Color getColorForIndex(int index) {
        if (index < PALETTE.length) {
            return PALETTE[index];
        }
        // Golden-angle hue distribution guarantees distinct colors for any number of slices beyond PALETTE
        float hue = ((index - PALETTE.length + 1) * 0.618033988749895f) % 1.0f;
        float sat = (index % 2 == 0) ? 0.72f : 0.85f;
        float bri = (index % 3 == 0) ? 0.78f : 0.90f;
        return Color.getHSBColor(hue, sat, bri);
    }

    public PieChartPanel() {
        setPreferredSize(new Dimension(280, 140));
        setMinimumSize(new Dimension(150, 100));
        setBackground(Color.WHITE);
    }

    public void setData(Map<String, Long> data) {
        labels.clear();
        values.clear();
        colors.clear();

        int colorIndex = 0;
        for (Map.Entry<String, Long> entry : data.entrySet()) {
            if (entry.getValue() > 0) {
                labels.add(entry.getKey());
                values.add(entry.getValue());
                colors.add(getColorForIndex(colorIndex));
                colorIndex++;
            }
        }
        revalidate();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int width = getWidth();
        int height = getHeight();

        if (values.isEmpty()) {
            g2.setColor(textColor);
            g2.setFont(new Font("SansSerif", Font.PLAIN, 12));
            String msg = "No tracking data available";
            int msgW = g2.getFontMetrics().stringWidth(msg);
            g2.drawString(msg, (width - msgW) / 2, height / 2);
            return;
        }

        long total = 0;
        for (long val : values) {
            total += val;
        }

        // Draw Pie (Left side)
        int padding = 15;
        int size = Math.min(width / 2 - padding, height - padding * 2);
        if (size < 10) size = 10;
        
        int x = padding + (width / 2 - padding - size) / 2;
        int y = padding + (height - padding * 2 - size) / 2;

        int startAngle = 0;
        for (int i = 0; i < values.size(); i++) {
            int arcAngle = (int) Math.round((double) values.get(i) * 360.0 / total);
            if (i == values.size() - 1) {
                arcAngle = 360 - startAngle;
            }

            g2.setColor(colors.get(i));
            g2.fillArc(x, y, size, size, startAngle, arcAngle);
            startAngle += arcAngle;
        }

        // Draw Legend (Right side)
        int legendX = width / 2 + 10;
        int legendY = padding + 6;
        int availableH = Math.max(1, height - legendY - 6);
        int stepY = labels.isEmpty() ? 18 : Math.max(13, Math.min(18, availableH / labels.size()));
        g2.setFont(new Font("SansSerif", Font.PLAIN, stepY <= 14 ? 10 : 11));

        for (int i = 0; i < labels.size(); i++) {
            if (legendY + stepY - 2 > height) {
                break; // Out of bounds
            }
            g2.setColor(colors.get(i));
            g2.fillRect(legendX, legendY, 10, 10);

            g2.setColor(textColor);
            String percentLabel = String.format("%s (%.0f%%)", labels.get(i), (double) values.get(i) * 100.0 / total);
            g2.drawString(percentLabel, legendX + 16, legendY + 9);
            legendY += stepY;
        }
    }

    private Color textColor = Color.DARK_GRAY;

    public void setTextColor(Color color) {
        this.textColor = color;
        repaint();
    }
}
