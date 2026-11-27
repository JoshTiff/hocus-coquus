package com.hocuscoquus.hocuscoquus.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountProfileUpdateRequest(
        @NotBlank @Size(max = 255) String firstName,
        @NotBlank @Email @Size(max = 255) String email,
        String currentPassword,
        @Size(max = 255) String newPassword) {
}
