package com.github.rylxes.softdelete.it;

import com.github.rylxes.softdelete.SoftDeleteActorProvider;
import com.github.rylxes.softdelete.event.SoftDeleteEvent;
import com.github.rylxes.softdelete.event.TrashPurgedEvent;
import com.github.rylxes.softdelete.purge.SoftDeletePurgeLock;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Zero-config consumer: no @EnableJpaRepositories, no @EnableScheduling.
 */
@SpringBootApplication
public class TestApplication {

    /** Records every library event. */
    public static class EventRecorder {
        public final List<ApplicationEvent> events = new CopyOnWriteArrayList<>();

        @EventListener
        public void on(SoftDeleteEvent e) {
            events.add(e);
        }

        @EventListener
        public void on(TrashPurgedEvent e) {
            events.add(e);
        }
    }

    /** Purge lock the tests can close. */
    public static class TogglePurgeLock implements SoftDeletePurgeLock {
        public volatile boolean available = true;

        @Override
        public boolean tryAcquire() {
            return available;
        }

        @Override
        public void release() {
        }
    }

    @Bean
    public EventRecorder eventRecorder() {
        return new EventRecorder();
    }

    @Bean
    public TogglePurgeLock togglePurgeLock() {
        return new TogglePurgeLock();
    }

    @Bean
    public SoftDeleteActorProvider testActor() {
        return () -> "tester";
    }
}
