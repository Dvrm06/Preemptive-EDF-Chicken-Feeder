import javax.swing.*;
import java.awt.*;
import java.util.List;

public class ChartPanel extends JPanel {
    private final List<Chicken> chickens;

    // 10 tavuk için birbirinden belirgin 10 farklı renk
    private static final Color[] CHICKEN_COLORS = {
            new Color(220, 38, 38),   // Tavuk 0 - Kırmızı
            new Color(37, 99, 235),   // Tavuk 1 - Mavi
            new Color(22, 163, 74),   // Tavuk 2 - Yeşil
            new Color(147, 51, 234),  // Tavuk 3 - Mor
            new Color(234, 88, 12),   // Tavuk 4 - Turuncu
            new Color(6, 182, 212),   // Tavuk 5 - Camgöbeği
            new Color(219, 39, 119),  // Tavuk 6 - Pembe
            new Color(101, 163, 13),  // Tavuk 7 - Zeytin Yeşili
            new Color(120, 53, 15),   // Tavuk 8 - Kahverengi
            new Color(30, 41, 59)     // Tavuk 9 - Koyu Lacivert
    };

    public ChartPanel(List<Chicken> chickens) {
        this.chickens = chickens;
        setBackground(Color.WHITE);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int width = getWidth();
        int height = getHeight();
        int leftPad = 65;
        int rightPad = 120;
        int topPad = 40;
        int bottomPad = 55;

        int plotW = width - leftPad - rightPad;
        int plotH = height - topPad - bottomPad;
        int zeroY = topPad + plotH / 2; // %0 doygunluk çizgisi

        // Arka plan ızgara ve %0 kesikli referans çizgisi
        g2.setColor(new Color(230, 230, 230));
        for (int p = -100; p <= 100; p += 25) {
            int y = zeroY - (int) ((p / 100.0) * (plotH / 2.0));
            g2.drawLine(leftPad, y, leftPad + plotW, y);
            g2.setColor(Color.DARK_GRAY);
            g2.drawString(p + "%", 18, y + 4);
            g2.setColor(new Color(230, 230, 230));
        }

        // %0 sınır çizgisi (Kesikli)
        Stroke oldStroke = g2.getStroke();
        g2.setColor(Color.GRAY);
        g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[]{6}, 0));
        g2.drawLine(leftPad, zeroY, leftPad + plotW, zeroY);
        g2.setStroke(oldStroke);

        // Eksen çizgileri
        g2.setColor(Color.BLACK);
        g2.drawLine(leftPad, topPad, leftPad, topPad + plotH);
        g2.drawLine(leftPad, topPad + plotH, leftPad + plotW, topPad + plotH);

        // X ekseni zaman etiketleri (0 - 90 sn)
        for (int sec = 0; sec <= 90; sec += 10) {
            int x = leftPad + (int) ((sec / 90.0) * plotW);
            g2.drawLine(x, topPad + plotH, x, topPad + plotH + 5);
            g2.drawString(sec + "s", x - 8, topPad + plotH + 22);
        }
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        g2.drawString("Zaman (sn)", leftPad + plotW / 2 - 30, height - 12);
        g2.drawString("90 Saniyelik Zaman / Doygunluk Grafiği (-%100 Ölüm / +%100 Tam Tok)", leftPad, 22);

        // 10 tavuğun çizgilerini çiz
        g2.setStroke(new BasicStroke(2.0f));
        for (int i = 0; i < chickens.size(); i++) {
            Chicken c = chickens.get(i);
            List<Double> history = c.getSaturationHistory();
            g2.setColor(CHICKEN_COLORS[i % CHICKEN_COLORS.length]);

            synchronized (history) {
                for (int t = 0; t < history.size() - 1; t++) {
                    int x1 = leftPad + (int) ((t / 90.0) * plotW);
                    int y1 = zeroY - (int) ((history.get(t) / 100.0) * (plotH / 2.0));
                    int x2 = leftPad + (int) (((t + 1) / 90.0) * plotW);
                    int y2 = zeroY - (int) ((history.get(t + 1) / 100.0) * (plotH / 2.0));
                    g2.drawLine(x1, y1, x2, y2);
                }
            }

            // Sağ tarafta Lejant (Tavuk 0 - Tavuk 9)
            int legendX = leftPad + plotW + 18;
            int legendY = topPad + 20 + (i * 24);
            g2.fillRect(legendX, legendY - 10, 12, 12);
            g2.drawString("Tavuk " + c.getChickenId() + (c.isDead() ? " (ÖLÜ)" : ""), legendX + 18, legendY);
        }
    }
}