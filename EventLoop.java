
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

public class EventLoop {

    static final class MiniLoop {
        private final ArrayDeque<Runnable> queue = new ArrayDeque<>();

        void post(Runnable r) {
            queue.addLast(r);
        }

        void run() {
            while (!queue.isEmpty()) {
                queue.pollFirst().run();
            }
        }
    }

    static void demo() {
        MiniLoop mini = new MiniLoop();
        List<String> out = new ArrayList<>();

        mini.post(() -> {
            out.add("A");
            mini.post(() -> out.add("C"));
            out.add("B");
        });

        mini.run();

        System.out.println("MiniLoop без таймерів: " + out);
        System.out.println("Задачу C поставили посеред задачі A, виконалася вона останньою.\n");
    }

    static final class Loop {

        record Timer(long dueAt, Runnable job) {}

        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();

        final PriorityQueue<Timer> timers =
                new PriorityQueue<>(Comparator.comparingLong(Timer::dueAt));

        static long now() {
            return System.nanoTime() / 1_000_000L;
        }

        static void sleepMs(long ms) {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        void submit(Runnable r) {
            tasks.addLast(r);
        }

        void setTimeout(long delayMs, Runnable r) {
            timers.add(new Timer(now() + delayMs, r));
        }

        Runnable poll() {
            if (!tasks.isEmpty()) {
                return tasks.pollFirst();
            }

            Timer timer = timers.peek();

            if (timer != null && timer.dueAt() <= now()) {
                return timers.poll().job();
            }

            return null;
        }

        void run() {
            while (!tasks.isEmpty() || !timers.isEmpty()) {
                Runnable r = poll();

                if (r != null) {
                    r.run();
                    continue;
                }

                long wait = timers.peek().dueAt() - now();

                if (wait > 0) {
                    sleepMs(wait);
                }
            }
        }
    }

    static String[] order() {
        Loop loop = new Loop();
        List<String> out = new ArrayList<>();

        loop.submit(() -> out.add("1"));
        loop.setTimeout(0, () -> out.add("2"));
        loop.submit(() -> out.add("3"));

        String beforeRun = String.join(",", out);

        loop.run();

        return new String[]{beforeRun, String.join(",", out)};
    }

    static Map<String, Long> timers() {
        Loop loop = new Loop();
        Map<String, Long> fired = new LinkedHashMap<>();

        long t0 = Loop.now();

        loop.setTimeout(60, () -> fired.put("c", Loop.now() - t0));
        loop.setTimeout(20, () -> fired.put("a", Loop.now() - t0));
        loop.setTimeout(40, () -> fired.put("b", Loop.now() - t0));

        loop.run();

        return fired;
    }

    static long timerUnderLoad(long blockMs) {
        Loop loop = new Loop();
        long[] firedAt = {-1};

        long t0 = Loop.now();

        if (blockMs > 0) {
            loop.submit(() -> burn(blockMs));
        }

        loop.setTimeout(100, () -> firedAt[0] = Loop.now() - t0);

        loop.run();

        return firedAt[0];
    }

    static void burn(long ms) {
        long end = System.nanoTime() + ms * 1_000_000L;

        while (System.nanoTime() < end) {
        }
    }

    public static void main(String[] args) {
        demo();

        String[] o = order();

        System.out.println("1. Вивід до run(): [" + o[0] + "], після run(): [" + o[1] + "]");
        System.out.println("   Задачі мають пріоритет над таймерами, тому 1,3,2, а не 1,2,3.");

        System.out.println("2. Таймери, зареєстровані 60/20/40: " + timers());
        System.out.println("   Порядок задає дедлайн, а не реєстрація.");

        System.out.println("3. Таймер на 100 мс у вільному лупі: " + timerUnderLoad(0) + " мс");
        System.out.println("   Той самий таймер, коли задача рахує 800 мс: " + timerUnderLoad(800) + " мс");
        System.out.println("   Один потік: поки задача рахує, таймер чекає. Це і є лаг event loop.");
    }
}
