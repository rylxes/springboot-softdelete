package com.github.rylxes.softdelete.purge;

import com.github.rylxes.softdelete.config.SoftDeleteProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;

import java.util.TimeZone;

/**
 * Runs {@link SoftDeletePurger#purgeAll()} on {@code softdelete.purge.cron}, on its own thread.
 * Created only when {@code softdelete.purge.enabled=true}; no {@code @EnableScheduling} needed.
 */
public class SoftDeletePurgeScheduler implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(SoftDeletePurgeScheduler.class);

    private final SoftDeletePurger purger;
    private final SoftDeleteProperties properties;
    private ThreadPoolTaskScheduler scheduler;

    public SoftDeletePurgeScheduler(SoftDeletePurger purger, SoftDeleteProperties properties) {
        this.purger = purger;
        this.properties = properties;
    }

    @Override
    public void afterPropertiesSet() {
        scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("softdelete-purge-");
        scheduler.setDaemon(true);
        scheduler.initialize();
        String cron = properties.getPurge().getCron();
        scheduler.schedule(new Runnable() {
            @Override
            public void run() {
                try {
                    purger.purgeAll();
                } catch (RuntimeException e) {
                    log.error("Soft delete purge run failed", e);
                }
            }
        }, new CronTrigger(cron, TimeZone.getTimeZone(properties.getPurge().getZone())));
        log.info("Soft delete purge scheduled: cron '{}' ({}), retention {}{}", cron, properties.getPurge().getZone(),
                properties.getPurge().getRetention(), properties.getPurge().isDryRun() ? ", dry run" : "");
    }

    @Override
    public void destroy() {
        if (scheduler != null) {
            scheduler.shutdown();
        }
    }
}
