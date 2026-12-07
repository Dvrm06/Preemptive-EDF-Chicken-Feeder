import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;

public class Main extends JFrame {
    private static final int SIMULATION_DURATION_SEC = 90; // Tam 1.5 dakika (90 sn)

    private final List<Chicken> chickens = new ArrayList<>();
    private final List<ChickenCard> cards = new ArrayList<>();
    private final FeederMonitor monitor = new FeederMonitor();
    private final JLabel timerLabel = new JLabel("Geçen Süre: 0 / 90 sn");
    private int elapsedSeconds = 0;
    private Timer uiTimer;

    public Main(boolean useModifiedScenario) {
        setTitle("Kesintili (Preemptive) EDF Yemlik Monitörü - Gerçek Zamanlı Sistemler");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1340, 860);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(8, 8));

        // Üst Bilgi Çubuğu
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBorder(new EmptyBorder(10, 16, 10, 16));
        topBar.setBackground(new Color(30, 41, 59));

        JLabel titleLabel = new JLabel(useModifiedScenario
                ? "Senaryo 2: Modifiye Zorlu Set (T0: S=10, T2: S=11, T8: S=12)"
                : "Senaryo 1: Varsayılan Zorlu Veri Seti (Yemlik Kapasitesi: 3 Tavuk)");
        titleLabel.setForeground(Color.WHITE);
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 15));

        timerLabel.setForeground(new Color(134, 239, 172));
        timerLabel.setFont(new Font("SansSerif", Font.BOLD, 16));

        topBar.add(titleLabel, BorderLayout.WEST);
        topBar.add(timerLabel, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // 10 Tavuk için 5 Satır x 2 Sütun Grid Paneli
        JPanel gridPanel = new JPanel(new GridLayout(5, 2, 12, 10));
        gridPanel.setBorder(new EmptyBorder(10, 12, 10, 12));
        gridPanel.setBackground(new Color(226, 232, 240));

        int[][] params = getScenarioParameters(useModifiedScenario);
        for (int i = 0; i < 10; i++) {
            Chicken c = new Chicken(i, params[i][0], params[i][1], params[i][2], monitor);
            chickens.add(c);
            ChickenCard card = new ChickenCard(c);
            cards.add(card);
            gridPanel.add(card);
        }

        add(gridPanel, BorderLayout.CENTER);
        startSimulation();
    }

    // Yönergedeki Test Veri Setleri (C, T, S)
    private int[][] getScenarioParameters(boolean modified) {
        int s0 = modified ? 10 : 25;
        int s2 = modified ? 11 : 22;
        int s8 = modified ? 12 : 24;

        return new int[][]{
                {15, 20, s0}, // Tavuk 0
                {4,  15, 6},  // Tavuk 1
                {12, 25, s2}, // Tavuk 2
                {5,  12, 7},  // Tavuk 3
                {15, 30, 28}, // Tavuk 4
                {6,  18, 8},  // Tavuk 5
                {10, 22, 15}, // Tavuk 6
                {3,  10, 4},  // Tavuk 7
                {14, 28, s8}, // Tavuk 8
                {7,  19, 10}  // Tavuk 9
        };
    }

    private void startSimulation() {
        for (Chicken c : chickens) {
            c.recordSaturationSnapshot();
            c.start();
        }

        uiTimer = new Timer(1000, e -> {
            elapsedSeconds++;
            timerLabel.setText("Geçen Süre: " + elapsedSeconds + " / " + SIMULATION_DURATION_SEC + " sn");

            for (int i = 0; i < chickens.size(); i++) {
                chickens.get(i).recordSaturationSnapshot();
                cards.get(i).refresh();
            }

            if (elapsedSeconds >= SIMULATION_DURATION_SEC) {
                uiTimer.stop();
                monitor.stopSimulation();
                for (Chicken c : chickens) {
                    c.stopChicken();
                }
                showFinalChart();
            }
        });
        uiTimer.start();
    }

    private void showFinalChart() {
        JFrame chartFrame = new JFrame("90 Saniyelik Zaman / Doygunluk Grafiği");
        chartFrame.setSize(1200, 720);
        chartFrame.setLocationRelativeTo(this);
        chartFrame.add(new ChartPanel(chickens));
        chartFrame.setVisible(true);
    }

    // Her bir tavuk kartının görsel bileşeni
    private static class ChickenCard extends JPanel {
        private final Chicken chicken;
        private final JLabel titleLbl;
        private final JLabel statusLbl;
        private final JProgressBar eatBar;
        private final JProgressBar fullBar;
        private final JProgressBar hungerBar;

        public ChickenCard(Chicken chicken) {
            this.chicken = chicken;
            setLayout(new BorderLayout(6, 5));
            setBorder(BorderFactory.createCompoundBorder(
                    new LineBorder(new Color(100, 116, 139), 1, true),
                    new EmptyBorder(6, 12, 6, 12)
            ));

            JPanel header = new JPanel(new BorderLayout());
            header.setOpaque(false);
            titleLbl = new JLabel("Tavuk " + chicken.getChickenId());
            titleLbl.setFont(new Font("SansSerif", Font.BOLD, 14));

            statusLbl = new JLabel("Durum: FULL", SwingConstants.CENTER);
            statusLbl.setFont(new Font("SansSerif", Font.BOLD, 14));

            header.add(titleLbl, BorderLayout.WEST);
            header.add(statusLbl, BorderLayout.CENTER);
            add(header, BorderLayout.NORTH);

            JPanel barsPanel = new JPanel(new GridLayout(3, 1, 2, 4));
            barsPanel.setOpaque(false);

            eatBar = createStyledBar(new Color(34, 197, 94));     // Yeşil: Yeme Süresi (C) - Artar
            fullBar = createStyledBar(new Color(59, 130, 246));   // Mavi: Kalan Tokluk (T) - Azalır
            hungerBar = createStyledBar(new Color(239, 68, 68));  // Kırmızı: Kalan Deadline (S) - Azalır

            barsPanel.add(wrapBar("Yeme Süresi (C):", eatBar));
            barsPanel.add(wrapBar("Tokluk Süresi (T):", fullBar));
            barsPanel.add(wrapBar("Açlık Deadline (S):", hungerBar));

            add(barsPanel, BorderLayout.CENTER);
            refresh();
        }

        private JProgressBar createStyledBar(Color fg) {
            JProgressBar bar = new JProgressBar();
            bar.setStringPainted(true);
            bar.setForeground(fg);
            bar.setBackground(Color.WHITE);
            bar.setFont(new Font("SansSerif", Font.BOLD, 12));
            return bar;
        }

        private JPanel wrapBar(String labelText, JProgressBar bar) {
            JPanel p = new JPanel(new BorderLayout(8, 0));
            p.setOpaque(false);
            JLabel lbl = new JLabel(labelText);
            lbl.setFont(new Font("SansSerif", Font.BOLD, 11));
            lbl.setPreferredSize(new Dimension(125, 18));
            p.add(lbl, BorderLayout.WEST);
            p.add(bar, BorderLayout.CENTER);
            return p;
        }

        public void refresh() {
            ChickenState st = chicken.getChickenState();
            statusLbl.setText("Durum: " + st.toString());

            int maxC = chicken.getFullEatTimeC();
            int maxT = Math.max(1, chicken.getCurrentFullTotal());
            int maxS = chicken.getStarvationLimitS();

            int eatVal;
            int remainingT;
            int remainingS;

            switch (st) {
                case FULL:
                    // Tokken: Yeme barı boş (0/C), Tokluk barı azalıyor, Deadline barı tam dolu (S/S)
                    eatVal = 0;
                    remainingT = Math.max(0, maxT - chicken.getFullElapsed());
                    remainingS = maxS;
                    break;
                case EATING:
                    // Yiyorken: Yeme barı doluyor, Tokluk barı boş (0/T), Deadline barı tam dolu (S/S)
                    eatVal = chicken.getEatElapsed();
                    remainingT = 0;
                    remainingS = maxS;
                    break;
                case HUNGRY:
                    // Acıkmışken: Yeme barı boş (0/C), Tokluk barı boş (0/T), Deadline barı geri sayıyor
                    eatVal = 0;
                    remainingT = 0;
                    remainingS = Math.max(0, maxS - chicken.getHungerElapsed());
                    break;
                case DEAD:
                default:
                    // Ölüyken: Tüm barlar sıfır
                    eatVal = 0;
                    remainingT = 0;
                    remainingS = 0;
                    break;
            }

            // 1. Yeme Süresi (Artan)
            eatBar.setMaximum(maxC);
            eatBar.setValue(eatVal);
            eatBar.setString(eatVal + " / " + maxC + " sn");

            // 2. Kalan Tokluk Süresi (Azalan)
            fullBar.setMaximum(maxT);
            fullBar.setValue(remainingT);
            fullBar.setString(remainingT + " / " + maxT + " sn");

            // 3. Kalan Açlık Deadline Süresi (Azalan)
            hungerBar.setMaximum(maxS);
            hungerBar.setValue(remainingS);
            hungerBar.setString(remainingS + " / " + maxS + " sn");

            // Kart Arka Plan Renkleri
            switch (st) {
                case FULL:
                    setBackground(new Color(224, 242, 254)); // Açık mavi
                    statusLbl.setForeground(new Color(3, 105, 161));
                    break;
                case EATING:
                    setBackground(new Color(187, 247, 208)); // Açık yeşil
                    statusLbl.setForeground(new Color(21, 128, 61));
                    break;
                case HUNGRY:
                    setBackground(new Color(254, 240, 138)); // Dikkat çekici sarı
                    statusLbl.setForeground(new Color(161, 98, 7));
                    break;
                case DEAD:
                    setBackground(new Color(120, 113, 108)); // Koyu gri-kahve
                    statusLbl.setForeground(new Color(254, 202, 202));
                    break;
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Object[] options = {
                    "1. Varsayılan Zorlu Set (S0=25, S2=22, S8=24)",
                    "2. Modifiye Set (S0=10, S2=11, S8=12)"
            };
            int choice = JOptionPane.showOptionDialog(
                    null,
                    "Çalıştırmak istediğiniz test veri setini seçin:",
                    "EDF Tavuk Çiftliği Simülasyonu",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.QUESTION_MESSAGE,
                    null,
                    options,
                    options[0]
            );
            boolean useModified = (choice == 1);
            new Main(useModified).setVisible(true);
        });
    }
}