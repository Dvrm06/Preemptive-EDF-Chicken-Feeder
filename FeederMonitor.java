import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class FeederMonitor {
    private static final int MAX_CAPACITY = 3; // Aynı anda en fazla 3 tavuk yiyebilir

    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition feederAvailable = lock.newCondition();

    // Mutlak deadline değeri en küçük (en acil) olan tavuk kuyruğun en önünde yer alır
    private final PriorityQueue<Chicken> waitingQueue = new PriorityQueue<>(
            Comparator.comparingInt(Chicken::getRemainingStarvationSec)
                      .thenComparingLong(Chicken::getAbsoluteDeadline)
    );

    // Şu anda yemlikte yemek yiyen tavuklar (maksimum 3)
    private final List<Chicken> eatingChickens = new ArrayList<>(MAX_CAPACITY);

    private volatile boolean simulationRunning = true;

    public void stopSimulation() {
        lock.lock();
        try {
            simulationRunning = false;
            feederAvailable.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Acıkan tavuk yemliğe girmek için bu metodu çağırır.
     * Dönerse yemliğe girmiş demektir (true), öldüyse veya simülasyon bittiyse false döner.
     */
    public boolean requestFeeder(Chicken chicken) {
        lock.lock();
        try {
            if (!simulationRunning || chicken.isDead()) {
                return false;
            }

            waitingQueue.add(chicken);

            // Yemlik doluysa ve yeni gelen tavuk içerideki en rahat tavuktan daha acilse -> PREEMPT!
            // Yemlik doluysa önce güvenlik tamponuna göre, yoksa güncellenen deadline'a göre kesinti dene
            if (eatingChickens.size() == MAX_CAPACITY) {
                if (!preemptForUrgentChicken(chicken)) {
                    Chicken victim = findMostRelaxedEatingChicken();
                    if (victim != null && chicken.getAbsoluteDeadline() < victim.getAbsoluteDeadline()) {
                        victim.triggerPreempt();
                    }
                }
            }

            // Kuyruğun başında olana ve yemlikte boş yer açılana kadar bekle
           // Kuyruktaki en acil tavuk (en az kalan ömür) olana ve yemlikte boş yer açılana kadar bekle
            // Kuyruğun o anki en acil tavuğu olana ve yemlikte boş yer açılana kadar bekle
            while (simulationRunning && !chicken.isDead()) {
                boolean isHead = (getMostUrgentWaitingChicken() == chicken);
                boolean hasSpace = (eatingChickens.size() < MAX_CAPACITY);

                if (isHead && hasSpace) {
                    waitingQueue.remove(chicken);
                    eatingChickens.add(chicken);
                    chicken.setState(ChickenState.EATING);
                    return true;
                }

                try {
                    feederAvailable.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            // Öldüyse veya simülasyon durduysa kuyruktan temizle
            waitingQueue.remove(chicken);
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Tavuk doyduğunda, kovulduğunda (preempt) veya simülasyon bittiğinde yemlikten ayrılır.
     */
    public void releaseFeeder(Chicken chicken) {
        lock.lock();
        try {
            if (eatingChickens.remove(chicken)) {
                feederAvailable.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Açlıktan ölen bir tavuğu bekleme kuyruğundan temizler ve diğerlerini uyandırır.
     */
    public void notifyChickenDied(Chicken chicken) {
        lock.lock();
        try {
            waitingQueue.remove(chicken);
            eatingChickens.remove(chicken);
            feederAvailable.signalAll();
        } finally {
            lock.unlock();
        }
    }

    // İçerideki tavuklar arasında deadline'ı en uzak (en büyük) olanı bulur
    // Kuyrukta bekleyen tavuk için her saniye yemliktekilerin tamponunu kontrol eder
    // Kuyrukta bekleyen tavuk için her saniye yemliktekilerin tamponunu kontrol eder
    // Birden fazla acil tavuk (<= 2 sn) bekliyorsa, her biri için içeriden uygun tavuk çıkarır
    public void checkUrgentPreemption(Chicken urgentChicken) {
        lock.lock();
        try {
            if (!simulationRunning || urgentChicken.isDead() || !waitingQueue.contains(urgentChicken)) {
                return;
            }
            int activeEaters = 0;
            for (Chicken c : eatingChickens) {
                if (!c.isPreempted()) {
                    activeEaters++;
                }
            }
            int urgentWaiters = 0;
            for (Chicken c : waitingQueue) {
                if (!c.isDead() && c.getRemainingStarvationSec() <= 2) {
                    urgentWaiters++;
                }
            }
            if (activeEaters > 0 && (activeEaters + urgentWaiters > MAX_CAPACITY || activeEaters == MAX_CAPACITY)) {
                preemptForUrgentChicken(urgentChicken);
            }
        } finally {
            lock.unlock();
        }
    }

    // Kuyrukta bekleyenler arasından O AN kalan ömrü en az olan tavuğu dinamik olarak seçer
    private Chicken getMostUrgentWaitingChicken() {
        Chicken best = null;
        for (Chicken c : waitingQueue) {
            if (c.isDead()) continue;
            if (best == null
                    || c.getRemainingStarvationSec() < best.getRemainingStarvationSec()
                    || (c.getRemainingStarvationSec() == best.getRemainingStarvationSec()
                        && c.getAbsoluteDeadline() < best.getAbsoluteDeadline())) {
                best = c;
            }
        }
        return best;
    }

    // Dışarıdakinin kalan ömrü, içeridekinin kovulma sonrası tamponundan küçükse en rahat olanı çıkarır
    private boolean preemptForUrgentChicken(Chicken urgentChicken) {
        Chicken bestVictim = null;
        int maxSafetyBuffer = urgentChicken.getRemainingStarvationSec();

        for (Chicken c : eatingChickens) {
            if (!c.isPreempted()) {
                int victimBuffer = c.getPostEvictionBuffer();
                if (victimBuffer > maxSafetyBuffer) {
                    maxSafetyBuffer = victimBuffer;
                    bestVictim = c;
                }
            }
        }

        if (bestVictim != null) {
            bestVictim.triggerPreempt();
            return true;
        }
        return false;
    }

    // İçerideki en az 1 sn yemiş tavuklar arasında deadline'ı en uzak olanı bulur
    private Chicken findMostRelaxedEatingChicken() {
        Chicken mostRelaxed = null;
        for (Chicken c : eatingChickens) {
            if (!c.isPreempted() && c.getEatElapsed() >= 1) {
                if (mostRelaxed == null || c.getAbsoluteDeadline() > mostRelaxed.getAbsoluteDeadline()) {
                    mostRelaxed = c;
                }
            }
        }
        return mostRelaxed;
    }
}