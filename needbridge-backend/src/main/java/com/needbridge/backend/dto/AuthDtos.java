package com.needbridge.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank String username,
            @NotBlank @Size(min = 8) String password,
            @NotBlank @Email String email,
            String role
    ) {}

    public record AdminRegisterRequest(
            @NotBlank String username,
            @NotBlank @Size(min = 8) String password,
            @NotBlank @Email String email,
            @NotBlank String adminSecretKey
    ) {}

    public record AdminLoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record AdminCreateRequest(
            @NotBlank String username,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8) String password
    ) {}

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {}

    public record AuthResponse(
            String token,
            String username,
            String email,
            String role,
            String verificationStatus
    ) {}

    public record ProfileResponse(
            String id,
            String username,
            String email,
            String role,
            String verificationStatus,
            boolean verified,
            UserDto providerProfile,
            UserDto volunteerProfile
    ) {}

    public record UpdateProfileRequest(
            String email,
            String phone
    ) {}

    public record UserDto(
            String organizationName,
            String contactPerson,
            String phone,
            String address,
            String verificationStatus,
            boolean active
    ) {}
}
