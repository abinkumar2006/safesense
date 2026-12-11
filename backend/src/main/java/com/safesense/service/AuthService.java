package com.safesense.service;

import com.safesense.dto.AuthDtos.AuthResponse;
import com.safesense.dto.AuthDtos.LoginRequest;
import com.safesense.dto.AuthDtos.RegisterRequest;
import com.safesense.dto.AuthDtos.UpdateProfileRequest;
import com.safesense.dto.AuthDtos.UserDto;
import com.safesense.exception.ApiException;
import com.safesense.model.GuardianContact;
import com.safesense.model.Role;
import com.safesense.model.User;
import com.safesense.repository.GuardianContactRepository;
import com.safesense.repository.UserRepository;
import com.safesense.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository users;
    private final GuardianContactRepository guardians;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, GuardianContactRepository guardians, PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.users = users;
        this.guardians = guardians;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /** Registers a CITIZEN account and links any guardian entries that already use this email. */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = normalize(req.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }
        User user = new User(req.fullName().trim(), email, passwordEncoder.encode(req.password()),
                blankToNull(req.phone()), Role.CITIZEN);
        users.save(user);
        for (GuardianContact g : guardians.findByEmailIgnoreCase(email)) {
            g.setLinkedUser(user);
        }
        return new AuthResponse(jwtService.generate(user), jwtService.getExpirationMs(), UserDto.of(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmailIgnoreCase(normalize(req.email()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        return new AuthResponse(jwtService.generate(user), jwtService.getExpirationMs(), UserDto.of(user));
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return UserDto.of(users.findById(userId).orElseThrow(() -> ApiException.notFound("User")));
    }

    @Transactional
    public UserDto updateProfile(Long userId, UpdateProfileRequest req) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (req.fullName() != null && !req.fullName().isBlank()) user.setFullName(req.fullName().trim());
        if (req.phone() != null) user.setPhone(blankToNull(req.phone()));
        if (req.safeWord() != null) {
            String word = req.safeWord().trim();
            if (!word.isEmpty() && word.length() < 3) {
                throw ApiException.badRequest("Safe word must be at least 3 characters");
            }
            user.setSafeWord(word.isEmpty() ? null : word);
        }
        if (req.voiceGuardianEnabled() != null) {
            if (req.voiceGuardianEnabled() && (user.getSafeWord() == null || user.getSafeWord().isBlank())) {
                throw ApiException.badRequest("Set a safe word before turning on Voice Guardian");
            }
            user.setVoiceGuardianEnabled(req.voiceGuardianEnabled());
        }
        return UserDto.of(user);
    }

    static String normalize(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
