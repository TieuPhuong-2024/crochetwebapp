package org.crochet.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record SignUpRequest(
        @NotBlank String name,
        @NotBlank @Email String email,
        @NotBlank String password) {

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }
}
