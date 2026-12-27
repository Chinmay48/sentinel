package com.paycore.demo.scheduler;

import com.paycore.demo.client.SentinelTelemetryClient;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class InfraMetricsShipper {

    private final SentinelTelemetryClient telemetryClient;
    private final DataSource dataSource;

    @Scheduled(fixedRate = 30000, initialDelay = 10000)
    public void shipInfraMetrics() {
        Map<String, Object> payload = new LinkedHashMap<>();

        MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
        long usedHeapMb = memoryBean.getHeapMemoryUsage().getUsed() / (1024 * 1024);
        long maxHeapMb = memoryBean.getHeapMemoryUsage().getMax() / (1024 * 1024);
        double heapPercent = maxHeapMb > 0 ? Math.round((usedHeapMb * 10000.0) / maxHeapMb) / 100.0 : 0.0;

        payload.put("jvmHeapUsedMb", usedHeapMb);
        payload.put("jvmHeapMaxMb", maxHeapMb);
        payload.put("jvmHeapUsagePercent", heapPercent);

        if (dataSource instanceof HikariDataSource hikari && hikari.getHikariPoolMXBean() != null) {
            HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
            int active = pool.getActiveConnections();
            int max = hikari.getMaximumPoolSize();
            double poolUsagePercent = max > 0 ? Math.round((active * 10000.0) / max) / 100.0 : 0.0;

            payload.put("dbActiveConnections", active);
            payload.put("dbMaxConnections", max);
            payload.put("dbPoolUsagePercent", poolUsagePercent);
        }

        telemetryClient.sendEvent(
                "INFRA",
                "METRICS_SNAPSHOT",
                "LOW",
                "127.0.0.1",
                "paycore-demo",
                payload
        );
    }
}