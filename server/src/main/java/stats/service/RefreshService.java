package stats.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import stats.config.StatsProperties;
import stats.repository.LoginRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

/**
 * Refreshes the continuous aggregates on request, the replacement of the backfills of the InfluxDB continuous
 * queries. Normally the refresh policies keep the aggregates up to date, this is for after an import of logins or
 * to recompute everything. Only one refresh runs at a time.
 */
@Service
public class RefreshService {

    private static final Logger LOG = LoggerFactory.getLogger(RefreshService.class);

    private final LoginRepository repository;
    private final StatsProperties properties;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public RefreshService(LoginRepository repository, StatsProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /**
     * Refresh the continuous aggregates whose name matches, in the background unless stats.refresh-async is false.
     *
     * @param force recompute every bucket instead of only the buckets with changed logins
     * @return false when a refresh is already running
     */
    public boolean refresh(String description, Predicate<String> views, boolean force) {
        if (!running.compareAndSet(false, true)) {
            LOG.warn("Not starting {}, a refresh is already running", description);
            return false;
        }
        Runnable task = () -> {
            try {
                doRefresh(description, LoginRepository.views().stream().filter(views).toList(), force);
            } finally {
                running.set(false);
            }
        };
        if (properties.refreshAsync()) {
            Thread.ofVirtual().name("refresh-continuous-aggregates").start(task);
        } else {
            task.run();
        }
        return true;
    }

    private void doRefresh(String description, List<String> views, boolean force) {
        Instant start = Instant.now();
        LOG.info("Started {}: refreshing {} continuous aggregates (force={})", description, views.size(), force);
        for (String view : views) {
            Instant viewStart = Instant.now();
            try {
                repository.refresh(view, force);
                LOG.info("Refreshed {} in {}", view, Duration.between(viewStart, Instant.now()));
            } catch (RuntimeException e) {
                LOG.error("Refreshing {} failed", view, e);
            }
        }
        LOG.info("Successfully finished {} in {}", description, Duration.between(start, Instant.now()));
    }
}
