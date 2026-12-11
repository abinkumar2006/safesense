package com.safesense.service;

import com.safesense.dto.PersonalDtos.GuardianDto;
import com.safesense.dto.PersonalDtos.GuardianRequest;
import com.safesense.exception.ApiException;
import com.safesense.model.GuardianContact;
import com.safesense.model.User;
import com.safesense.repository.GuardianContactRepository;
import com.safesense.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/** Guardian Circle: trusted contacts who are alerted on SOS and can follow live location. */
@Service
public class GuardianService {

    private static final int MAX_GUARDIANS = 10;

    private final GuardianContactRepository guardians;
    private final UserRepository users;

    public GuardianService(GuardianContactRepository guardians, UserRepository users) {
        this.guardians = guardians;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<GuardianDto> list(Long ownerId) {
        return guardians.findByOwnerIdWithLinkedUser(ownerId).stream().map(GuardianService::toDto).toList();
    }

    @Transactional
    public GuardianDto add(Long ownerId, GuardianRequest req) {
        String phone = blankToNull(req.phone());
        String email = req.email() == null || req.email().isBlank() ? null : req.email().trim().toLowerCase(Locale.ROOT);
        if (phone == null && email == null) {
            throw ApiException.badRequest("Add a phone number or an email so the guardian can be reached");
        }
        if (guardians.countByOwnerId(ownerId) >= MAX_GUARDIANS) {
            throw ApiException.badRequest("A Guardian Circle can have at most " + MAX_GUARDIANS + " people");
        }
        User owner = users.findById(ownerId).orElseThrow(() -> ApiException.notFound("User"));
        if (email != null && email.equalsIgnoreCase(owner.getEmail())) {
            throw ApiException.badRequest("You can't add yourself as a guardian");
        }
        GuardianContact g = new GuardianContact();
        g.setOwner(owner);
        g.setName(req.name().trim());
        g.setPhone(phone);
        g.setEmail(email);
        g.setRelationship(blankToNull(req.relationship()));
        if (email != null) users.findByEmailIgnoreCase(email).ifPresent(g::setLinkedUser);
        guardians.save(g);
        return toDto(g);
    }

    @Transactional
    public void remove(Long ownerId, Long id) {
        GuardianContact g = guardians.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> ApiException.notFound("Guardian"));
        guardians.delete(g);
    }

    static GuardianDto toDto(GuardianContact g) {
        return new GuardianDto(g.getId(), g.getName(), g.getPhone(), g.getEmail(), g.getRelationship(),
                g.getLinkedUser() != null, g.getCreatedAt());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
