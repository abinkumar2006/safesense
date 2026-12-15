package com.safesense.service;

import com.safesense.config.AppProperties;
import com.safesense.model.Enums.JourneyStatus;
import com.safesense.model.Enums.SosStatus;
import com.safesense.repository.LocationShareSessionRepository;
import com.safesense.repository.SleepJourneyRepository;
import com.safesense.repository.SosAlertRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

/**
 * Keeps the server awake while someone is protected. Free hosting (Render) puts an app to sleep after
 * 15 minutes without visitors, which would also pause the Sleep Protection watchdog - exactly when a
 * phone has gone quiet. While an SOS, a night journey or a live share is running, this pings the app's
 * own public address every 10 minutes; when nothing is running it does nothing.
 */
@Service
public class KeepAliveService {

    private static final Logger log = LoggerFactory.getLogger(KeepAliveService.class);

    private final AppProperties props;
    private final SosAlertRepository sos;
    private final SleepJourneyRepository journeys;
    private final LocationShareSessionRepository shares;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public KeepAliveService(AppProperties props, SosAlertRepository sos, SleepJourneyRepository journeys,
                            LocationShareSessionRepository shares) {
        this.props = props;
        this.sos = sos;
        this.journeys = journeys;
        this.shares = shares;
    }

    @Scheduled(fixedDelay = 600_000, initialDelay = 120_000)
    public void ping() {
        if (!props.hasPublicHttpsUrl()) return;
        try {
            boolean protecting = sos.countByStatus(SosStatus.ACTIVE) > 0
                    || journeys.countByStatus(JourneyStatus.ACTIVE) > 0
                    || shares.countByActiveTrueAndExpiresAtAfter(Instant.now()) > 0;
            if (!protecting) return;
            HttpRequest req = HttpRequest.newBuilder(URI.create(props.publicBase() + "/api/health"))
                    .timeout(Duration.ofSeconds(20)).GET().build();
            int status = http.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
            log.debug("Keep-alive ping: HTTP {}", status);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.debug("Keep-alive ping failed: {}", e.getMessage());
        }
    }
}
