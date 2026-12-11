package com.safesense.dto;

import com.safesense.model.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() { }

    public record RegisterRequest(
            @NotBlank(message = "is required") @Size(max = 120, message = "must be at most 120 characters") String fullName,
            @NotBlank(message = "is required") @Email(message = "must be a valid email address") @Size(max = 160) String email,
            @NotBlank(message = "is required") @Size(min = 8, max = 72, message = "must be 8-72 characters")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "must contain at least one letter and one number")
            String password,
            @Size(max = 30, message = "must be at most 30 characters")
            @Pattern(regexp = "^$|^[+0-9 ()-]{6,30}$", message = "must be a valid phone number") String phone
    ) { }

    public record LoginRequest(
            @NotBlank(message = "is required") @Email(message = "must be a valid email address") String email,
            @NotBlank(message = "is required") String password
    ) { }

    public record UpdateProfileRequest(
            @Size(min = 1, max = 120, message = "must be 1-120 characters") String fullName,
            @Size(max = 30) @Pattern(regexp = "^$|^[+0-9 ()-]{6,30}$", message = "must be a valid phone number") String phone,
            @Size(max = 60, message = "must be at most 60 characters") String safeWord,
            Boolean voiceGuardianEnabled
    ) { }

    public record UserDto(Long id, String fullName, String email, String phone, String role,
                          String safeWord, boolean voiceGuardianEnabled, Instant createdAt) {
        public static UserDto of(User u) {
            return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole().name(),
                    u.getSafeWord(), u.isVoiceGuardianEnabled(), u.getCreatedAt());
        }
    }

    public record AuthResponse(String token, long expiresInMs, UserDto user) { }
}
