package com.safesense.service;

import com.safesense.dto.FacilityDtos.FacilityDto;
import com.safesense.engine.BoundingBox;
import com.safesense.engine.GeoUtils;
import com.safesense.exception.ApiException;
import com.safesense.model.EmergencyFacility;
import com.safesense.model.Enums.FacilityType;
import com.safesense.repository.EmergencyFacilityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Nearest police stations, hospitals and fire stations. */
@Service
public class FacilityService {

    private static final double SEARCH_RADIUS_M = 25_000;

    private final EmergencyFacilityRepository facilities;

    public FacilityService(EmergencyFacilityRepository facilities) {
        this.facilities = facilities;
    }

    @Transactional(readOnly = true)
    public List<FacilityDto> nearby(double lat, double lng, String type, Integer limit) {
        SafetyService.validate(lat, lng);
        int lim = limit == null ? 12 : Math.max(1, Math.min(50, limit));
        BoundingBox box = BoundingBox.around(lat, lng, SEARCH_RADIUS_M);
        List<Long> ids;
        if (type == null || type.isBlank() || "ALL".equalsIgnoreCase(type)) {
            ids = facilities.findNearestIds(lat, lng, box.minLat(), box.minLng(), box.maxLat(), box.maxLng(), lim);
        } else {
            FacilityType t;
            try {
                t = FacilityType.valueOf(type.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("type must be POLICE, HOSPITAL, FIRE or ALL");
            }
            ids = facilities.findNearestIdsByType(lat, lng, t.name(), box.minLat(), box.minLng(), box.maxLat(), box.maxLng(), lim);
        }
        Map<Long, EmergencyFacility> byId = facilities.findAllById(ids).stream()
                .collect(Collectors.toMap(EmergencyFacility::getId, Function.identity()));
        return ids.stream()
                .map(byId::get)
                .filter(f -> f != null)
                .map(f -> FacilityDto.of(f, GeoUtils.haversine(lat, lng, f.getLat(), f.getLng())))
                .sorted(Comparator.comparingDouble(FacilityDto::distanceM))
                .toList();
    }
}
