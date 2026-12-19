package com.example.library.listener;

import com.example.library.service.CounterService;
import java.util.concurrent.*;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;

/** 由 StartupListener 在数据库检查通过后启动，在卸载 JDBC 驱动前关闭。 */
final class CounterListener implements ServletContextListener {
    private final CounterService service = new CounterService();
    private ScheduledExecutorService worker;

    @Override public void contextInitialized(ServletContextEvent event) {
        worker = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "library-counter");
            thread.setDaemon(true);
            return thread;
        });
        worker.scheduleWithFixedDelay(() -> {
            try {
                service.scan();
            } catch (RuntimeException e) {
                event.getServletContext().log("借阅检查失败，将于下一轮重试", e);
            }
        }, 0, 60, TimeUnit.SECONDS);
    }

    @Override public void contextDestroyed(ServletContextEvent event) {
        if (worker == null) return;
        worker.shutdownNow();
        try {
            if (!worker.awaitTermination(5, TimeUnit.SECONDS)) event.getServletContext().log("借阅检查仍在退出");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
