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
            Comparator.comparingLong(Chicken::getAbsoluteDeadline)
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
            if (eatingChickens.size() == MAX_CAPACITY) {
                Chicken victim = findMostRelaxedEatingChicken();
                if (victim != null && chicken.getAbsoluteDeadline() < victim.getAbsoluteDeadline()) {
                    victim.triggerPreempt();
                }
            }

            // Kuyruğun başında olana ve yemlikte boş yer açılana kadar bekle
            while (simulationRunning && !chicken.isDead()) {
                boolean isHead = (waitingQueue.peek() == chicken);
                boolean hasSpace = (eatingChickens.size() < MAX_CAPACITY);

                if (isHead && hasSpace) {
                    waitingQueue.poll();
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
    private Chicken findMostRelaxedEatingChicken() {
        Chicken mostRelaxed = null;
        for (Chicken c : eatingChickens) {
            if (!c.isPreempted()) {
                if (mostRelaxed == null || c.getAbsoluteDeadline() > mostRelaxed.getAbsoluteDeadline()) {
                    mostRelaxed = c;
                }
            }
        }
        return mostRelaxed;
    }
}