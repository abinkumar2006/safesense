package com.safesense.dto;

import com.safesense.model.EmergencyFacility;

public final class FacilityDtos {

    private FacilityDtos() { }

    public record FacilityDto(Long id, String name, String type, double lat, double lng, String phone, String address,
                              boolean open24h, Double distanceM) {
        public static FacilityDto of(EmergencyFacility f, Double distanceM) {
            return new FacilityDto(f.getId(), f.getName(), f.getType().name(), f.getLat(), f.getLng(), f.getPhone(),
                    f.getAddress(), f.isOpen24h(), distanceM == null ? null : (double) Math.round(distanceM));
        }
    }
}
