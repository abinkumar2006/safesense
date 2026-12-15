package com.safesense.dto;

import com.safesense.model.Enums.SosTrigger;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Personal-safety DTOs: guardians, SOS, live sharing and Sleep Protection journeys. */
public final class PersonalDtos {

    private PersonalDtos() { }

    // ---------------------------------------------------------------- guardians

    public record GuardianRequest(
            @NotBlank(message = "is required") @Size(max = 120) String name,
            @Size(max = 30) @Pattern(regexp = "^$|^[+0-9 ()-]{6,30}$", message = "must be a valid phone number") String phone,
            @Email(message = "must be a valid email address") @Size(max = 160) String email,
            @Size(max = 60) String relationship
    ) { }

    public record GuardianDto(Long id, String name, String phone, String email, String relationship,
                              boolean registeredUser, Instant createdAt, boolean telegramConnected) { }

    /** A guardian's personal Telegram invite: they open the link and press Start to get alerts. */
    public record TelegramInviteDto(String url, String botUsername, String shareText, boolean connected) { }

    /** What one alert channel can do on this server. */
    public record ChannelStatusDto(String channel, String provider, boolean configured, boolean ready, String detail) { }

    /** Alert channels for the Guardian Circle page. demoAccount: shared demo login, no outside messages. */
    public record NotifyChannelsDto(boolean demoAccount, String defaultCountryCode, List<ChannelStatusDto> channels) { }

    // ---------------------------------------------------------------- SOS

    public record SosRequest(
            @NotNull(message = "is required") @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull(message = "is required") @DecimalMin("-180") @DecimalMax("180") Double lng,
            Double accuracyM,
            SosTrigger trigger,
            @Size(max = 500) String message
    ) { }

    /** Outcome of one alert to one guardian on one channel. status: SENT, FAILED or SKIPPED. */
    public record DeliveryDto(Long guardianId, String guardianName, String guardianPhone, String channel,
                              String status, boolean delivered, String detail) { }

    public record SosAlertDto(Long id, String status, String trigger, double lat, double lng, String message,
                              Instant createdAt, Instant resolvedAt, String trackingToken, String trackingUrl,
                              Long shareSessionId, int notifiedCount, List<DeliveryDto> deliveries) { }

    // ---------------------------------------------------------------- live location sharing

    public record ShareStartRequest(
            @Min(value = 5, message = "must be at least 5 minutes") @Max(value = 480, message = "must be at most 8 hours")
            Integer durationMinutes,
            @DecimalMin("-90") @DecimalMax("90") Double lat,
            @DecimalMin("-180") @DecimalMax("180") Double lng
    ) { }

    public record LocationUpdateRequest(
            @NotNull(message = "is required") @DecimalMin("-90") @DecimalMax("90") Double lat,
            @NotNull(message = "is required") @DecimalMin("-180") @DecimalMax("180") Double lng,
            Double accuracyM
    ) { }

    public record ShareSessionDto(Long id, String token, String url, String purpose, boolean active,
                                  Instant startedAt, Instant expiresAt, Double lastLat, Double lastLng,
                                  Instant lastUpdateAt) { }

    /** What anyone with the link sees on /track/{token}. trail entries are [lat, lng]. */
    public record PublicTrackDto(String name, String purpose, boolean active, boolean expired,
                                 Instant startedAt, Instant expiresAt, Double lastLat, Double lastLng,
                                 Instant lastUpdateAt, List<double[]> trail, boolean sosActive, String sosTrigger,
                                 Instant sosCreatedAt, String destinationName, Double destLat, Double destLng) { }

    // ---------------------------------------------------------------- Sleep Protection Mode

    public record SleepStartRequest(
            @NotNull(message = "is required") @Valid CommonDtos.GeoPoint origin,
            @NotNull(message = "is required") @Valid CommonDtos.GeoPoint destination,
            @NotNull(message = "is required") Instant expectedArrival,
            @Min(value = 30, message = "must be at least 30 seconds") @Max(value = 3600, message = "must be at most 60 minutes")
            Integer checkInIntervalSec,
            @Min(value = 30, message = "must be at least 30 seconds") @Max(value = 1800, message = "must be at most 30 minutes")
            Integer responseTimeoutSec,
            @Min(value = 100, message = "must be at least 100 m") @Max(value = 5000, message = "must be at most 5 km")
            Integer deviationThresholdM
    ) { }

    public record SleepJourneyDto(Long id, String status, double originLat, double originLng, double destLat,
                                  double destLng, String destName, List<double[]> route, Instant expectedArrival,
                                  int checkInIntervalSec, int responseTimeoutSec, int deviationThresholdM,
                                  Instant lastCheckInAt, Instant nextCheckInAt, Instant pendingCheckSince,
                                  Instant checkDeadline, Double lastLat, Double lastLng, Double lastDeviationM,
                                  String trackingUrl, Long shareSessionId, String alertReason, Long sosAlertId,
                                  Instant startedAt, Instant endedAt) { }
}
