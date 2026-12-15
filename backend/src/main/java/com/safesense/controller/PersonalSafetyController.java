package com.safesense.controller;

import com.safesense.dto.CommonDtos.MessageResponse;
import com.safesense.dto.FacilityDtos.FacilityDto;
import com.safesense.dto.PersonalDtos.*;
import com.safesense.exception.ApiException;
import com.safesense.security.UserPrincipal;
import com.safesense.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Personal safety endpoints: SOS, Guardian Circle, live location sharing, Sleep Protection journeys and
 * nearby emergency facilities.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Personal safety", description = "SOS, guardians, live sharing, Sleep Protection, nearby help")
public class PersonalSafetyController {

    private final SosService sosService;
    private final GuardianService guardianService;
    private final ShareService shareService;
    private final SleepJourneyService journeyService;
    private final FacilityService facilityService;

    public PersonalSafetyController(SosService sosService, GuardianService guardianService, ShareService shareService,
                                    SleepJourneyService journeyService, FacilityService facilityService) {
        this.sosService = sosService;
        this.guardianService = guardianService;
        this.shareService = shareService;
        this.journeyService = journeyService;
        this.facilityService = facilityService;
    }

    // ---------------------------------------------------------------- SOS

    @PostMapping("/sos")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Raise an SOS: captures location, opens a tracking link and notifies guardians")
    public SosAlertDto sos(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody SosRequest request) {
        return sosService.trigger(p.getId(), request);
    }

    @PostMapping("/sos/{id}/resolve")
    @Operation(summary = "Mark an SOS as resolved (I'm safe)")
    public SosAlertDto resolveSos(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return sosService.resolve(p.getId(), id);
    }

    @GetMapping("/sos/mine")
    @Operation(summary = "My recent SOS alerts")
    public List<SosAlertDto> mySos(@AuthenticationPrincipal UserPrincipal p) {
        return sosService.mine(p.getId());
    }

    // ---------------------------------------------------------------- guardians

    @GetMapping("/guardians")
    @Operation(summary = "My Guardian Circle")
    public List<GuardianDto> guardians(@AuthenticationPrincipal UserPrincipal p) {
        return guardianService.list(p.getId());
    }

    @PostMapping("/guardians")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a trusted contact (phone numbers are stored in international format)")
    public GuardianDto addGuardian(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody GuardianRequest request) {
        return guardianService.add(p.getId(), request);
    }

    @DeleteMapping("/guardians/{id}")
    @Operation(summary = "Remove a trusted contact")
    public MessageResponse removeGuardian(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        guardianService.remove(p.getId(), id);
        return new MessageResponse("Guardian removed");
    }

    @GetMapping("/guardians/channels")
    @Operation(summary = "Alert channels on this server (in-app, Telegram, email, WhatsApp, SMS) and their status")
    public NotifyChannelsDto alertChannels(@AuthenticationPrincipal UserPrincipal p) {
        return guardianService.channels(p.getId());
    }

    @GetMapping("/guardians/{id}/telegram-invite")
    @Operation(summary = "Personal Telegram invite link for a guardian (they open it and press Start)")
    public TelegramInviteDto telegramInvite(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return guardianService.telegramInvite(p.getId(), id);
    }

    @PostMapping("/guardians/{id}/test")
    @Operation(summary = "Send a test alert to one guardian on every channel that can reach them")
    public List<DeliveryDto> testGuardian(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return guardianService.sendTest(p.getId(), id);
    }

    // ---------------------------------------------------------------- live location sharing

    @PostMapping("/share/start")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Start a live-location share and get a public tracking link")
    public ShareSessionDto startShare(@AuthenticationPrincipal UserPrincipal p,
                                      @Valid @RequestBody(required = false) ShareStartRequest request) {
        ShareStartRequest r = request == null ? new ShareStartRequest(60, null, null) : request;
        return shareService.start(p.getId(), r.durationMinutes(), r.lat(), r.lng());
    }

    @PostMapping("/share/{id}/location")
    @Operation(summary = "Push the current location to a live share")
    public ShareSessionDto shareLocation(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                         @Valid @RequestBody LocationUpdateRequest request) {
        return shareService.updateLocation(p.getId(), id, request.lat(), request.lng());
    }

    @PostMapping("/share/{id}/stop")
    @Operation(summary = "Stop a live share")
    public ShareSessionDto stopShare(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return shareService.stop(p.getId(), id);
    }

    @GetMapping("/share/active")
    @Operation(summary = "My currently live share session, if any (204 when none)")
    public ResponseEntity<ShareSessionDto> activeShare(@AuthenticationPrincipal UserPrincipal p) {
        return shareService.active(p.getId()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/share/public/{token}")
    @Operation(summary = "Public tracking view for /track/{token} (no login needed)")
    public PublicTrackDto publicTrack(@PathVariable String token) {
        return shareService.publicView(token);
    }

    // ---------------------------------------------------------------- Sleep Protection Mode

    @PostMapping("/journey/sleep/start")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Start a Sleep Protection journey (periodic check-ins + route deviation check)")
    public SleepJourneyDto startJourney(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody SleepStartRequest request) {
        return journeyService.start(p.getId(), request);
    }

    @PostMapping("/journey/sleep/{id}/checkin")
    @Operation(summary = "Answer a check-in: I'm awake and safe")
    public SleepJourneyDto checkIn(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return journeyService.checkIn(p.getId(), id);
    }

    @PostMapping("/journey/sleep/{id}/location")
    @Operation(summary = "Send the current location; triggers SOS when off-route beyond the threshold")
    public SleepJourneyDto journeyLocation(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id,
                                           @Valid @RequestBody LocationUpdateRequest request) {
        return journeyService.location(p.getId(), id, request.lat(), request.lng());
    }

    @PostMapping("/journey/sleep/{id}/end")
    @Operation(summary = "End the journey")
    public SleepJourneyDto endJourney(@AuthenticationPrincipal UserPrincipal p, @PathVariable Long id) {
        return journeyService.end(p.getId(), id);
    }

    @GetMapping("/journey/sleep/active")
    @Operation(summary = "My active (or alerted) journey, if any (204 when none)")
    public ResponseEntity<SleepJourneyDto> activeJourney(@AuthenticationPrincipal UserPrincipal p) {
        return journeyService.active(p.getId()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    // ---------------------------------------------------------------- facilities

    @GetMapping("/facilities/nearby")
    @Operation(summary = "Nearest police stations, hospitals and fire stations with distance",
            description = "type: POLICE, HOSPITAL, FIRE or ALL (default)")
    public List<FacilityDto> nearby(@RequestParam double lat, @RequestParam double lng,
                                    @RequestParam(required = false) String type,
                                    @RequestParam(required = false) Integer limit) {
        if (Double.isNaN(lat) || Double.isNaN(lng)) throw ApiException.badRequest("Invalid coordinates");
        return facilityService.nearby(lat, lng, type, limit);
    }
}
