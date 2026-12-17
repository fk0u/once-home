package tv.clean.home;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** The app's background pools: named threads (readable in ANR traces) that exit after 30 s idle, so a 1 GB TV
 *  doesn't keep a dozen parked stacks around between bursts of work. */
final class Pools {
    private Pools() {}

    static ExecutorService fixed(int threads, String name) {
        AtomicInteger n = new AtomicInteger();
        ThreadPoolExecutor ex = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(),
                r -> { Thread t = new Thread(r, "once-" + name + "-" + n.incrementAndGet()); t.setDaemon(true); return t; });
        ex.allowCoreThreadTimeOut(true);
        return ex;
    }

    static ExecutorService single(String name) { return fixed(1, name); }
}
