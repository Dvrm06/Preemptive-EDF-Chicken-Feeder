import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Chicken extends Thread {
    private final int id;
    private final int fullEatTimeC;      // Ci: Tam doyma süresi (sn)
    private final int fullSatietyTimeT;  // Ti: Tam tok kalma süresi (sn)
    private final int starvationLimitS;  // Si: Açlık ölüm eşiği (sn)
    private final FeederMonitor monitor;

    private volatile ChickenState state = ChickenState.FULL;
    private volatile boolean preempted = false;
    private volatile boolean running = true;

    // İlerleme çubukları ve hesaplamalar için anlık sayaçlar (saniye cinsinden)
    private volatile int eatElapsed = 0;
    private volatile int currentFullTotal;
    private volatile int fullElapsed = 0;
    private volatile int hungerElapsed = 0;

    // EDF sıralaması için mutlak deadline (ms)
    private volatile long absoluteDeadline = Long.MAX_VALUE;

    // 90 saniyelik grafik için saniyelik doygunluk geçmişi (-100 ile +100 arası)
    private final List<Double> saturationHistory = Collections.synchronizedList(new ArrayList<>());

    public Chicken(int id, int c, int t, int s, FeederMonitor monitor) {
        this.id = id;
        this.fullEatTimeC = c;
        this.fullSatietyTimeT = t;
        this.starvationLimitS = s;
        this.monitor = monitor;
        this.currentFullTotal = t; // Başlangıçta tam tok başlar
        setName("Tavuk-" + id);
    }

    @Override
    public void run() {
        while (running && state != ChickenState.DEAD) {
            if (state == ChickenState.FULL) {
                runFullPhase();
            } else if (state == ChickenState.HUNGRY) {
                runHungryAndEatingPhase();
            }
        }
    }

    // 1. AŞAMA: TOK (FULL) EVRESİ
    private void runFullPhase() {
        fullElapsed = 0;
        eatElapsed = 0;
        hungerElapsed = 0;

        while (running && fullElapsed < currentFullTotal) {
            sleepOneSecond();
            if (!running) return;
            fullElapsed++;
        }

        if (!running) return;

        // Tokluk bitti -> Acıkma ve Mutlak Deadline belirleme anı
        state = ChickenState.HUNGRY;
        hungerElapsed = 0;
        absoluteDeadline = System.currentTimeMillis() + (starvationLimitS * 1000L);
    }

    // 2. AŞAMA: ACIKTI (HUNGRY) VE YEME (EATING) EVRESİ
    private void runHungryAndEatingPhase() {
        // Arka planda açlık sayacını işleten yardımcı izleyici (tavuk kuyrukta beklerken ölüm kontrolü)
       Thread hungerWatchdog = new Thread(() -> {
            while (running && state == ChickenState.HUNGRY) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    break;
                }
                if (!running || state != ChickenState.HUNGRY) break;

                hungerElapsed++;
                if (hungerElapsed >= starvationLimitS) {
                    state = ChickenState.DEAD;
                    monitor.notifyChickenDied(this);
                    this.interrupt(); // Bekleyen tavuk thread'ini uyandır
                    break;
                } else {
                    monitor.checkUrgentPreemption(this);
                }
            }
        });
        hungerWatchdog.setDaemon(true);
        hungerWatchdog.start();

        // Yemlikten yer talep et (EDF kuyruğuna gir)
        boolean entered = monitor.requestFeeder(this);
        hungerWatchdog.interrupt();

        if (!entered || state == ChickenState.DEAD || !running) {
            return;
        }

        // Yemliğe girdi -> YEME (EATING) EVRESİ
        // Yemliğe girdi -> YEME (EATING) EVRESİ
        // Yemliğe girdi -> YEME (EATING) EVRESİ
        preempted = false;
        eatElapsed = 0;
        hungerElapsed = 0;

        boolean wasPreempted = false;
        try {
            while (running && eatElapsed < fullEatTimeC && !preempted) {
                sleepOneSecond();
                if (!running) break;
                if (!preempted) {
                    eatElapsed++;
                }
            }
            wasPreempted = preempted;
        } finally {
            // Yemlikten çıkmadan ÖNCE durumu EATING'den çıkar (4 tavuğun aynı anda yeşil görünmesini engeller)
            if (running && state != ChickenState.DEAD) {
                if (wasPreempted) {
                    int proportionalT = (int) Math.round(fullSatietyTimeT * ((double) eatElapsed / fullEatTimeC));
                    preempted = false;
                    if (proportionalT > 0) {
                        currentFullTotal = proportionalT;
                        state = ChickenState.FULL;
                    } else {
                        state = ChickenState.HUNGRY;
                    }
                } else if (eatElapsed >= fullEatTimeC) {
                    currentFullTotal = fullSatietyTimeT;
                    state = ChickenState.FULL;
                } else {
                    state = ChickenState.HUNGRY;
                }
            }
            monitor.releaseFeeder(this);
        }
    }


    private void sleepOneSecond() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            // Preempt veya simülasyon durdurma sinyali geldiğinde uyku kesilir
        }
    }

    public void triggerPreempt() {
        this.preempted = true;
        this.interrupt();
    }

   public int getPostEvictionBuffer() {
        if (eatElapsed < 1) {
            return -1; // En az 1 saniye yemeden kovulmasın (0/15 takılmasını önler)
        }
        int proportionalT = (int) Math.round(fullSatietyTimeT * ((double) eatElapsed / fullEatTimeC));
        return proportionalT + starvationLimitS;
    }

    public int getRemainingStarvationSec() {
        return Math.max(0, starvationLimitS - hungerElapsed);
    }

    public void stopChicken() {
        this.running = false;
        this.interrupt();
    }

    /**
     * Grafik için anlık yüzdelik doygunluk değerini (-100 ile +100) kaydeder.
     */
    public void recordSaturationSnapshot() {
        double value;
        switch (state) {
            case FULL:
                if (currentFullTotal <= 0) value = 0;
                else value = 100.0 * (1.0 - ((double) fullElapsed / currentFullTotal));
                break;
            case EATING:
                value = 100.0 * ((double) eatElapsed / fullEatTimeC);
                break;
            case HUNGRY:
                value = -100.0 * ((double) hungerElapsed / starvationLimitS);
                break;
            case DEAD:
            default:
                value = -100.0;
                break;
        }
        saturationHistory.add(Math.max(-100.0, Math.min(100.0, value)));
    }

    // Getter & Setter Metotları
    public int getChickenId() { return id; }
    public int getFullEatTimeC() { return fullEatTimeC; }
    public int getCurrentFullTotal() { return currentFullTotal; }
    public int getStarvationLimitS() { return starvationLimitS; }
    public int getEatElapsed() { return eatElapsed; }
    public int getFullElapsed() { return fullElapsed; }
    public int getHungerElapsed() { return hungerElapsed; }
    public ChickenState getChickenState() { return state; }
    public void setState(ChickenState state) { this.state = state; }
    public boolean isPreempted() { return preempted; }
    public boolean isDead() { return state == ChickenState.DEAD; }
    public long getAbsoluteDeadline() { return absoluteDeadline; }
    public List<Double> getSaturationHistory() { return saturationHistory; }
}