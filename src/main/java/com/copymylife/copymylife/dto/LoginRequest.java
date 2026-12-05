package com.copymylife.copymylife.dto;

import jakarta.validation.constraints.NotBlank;

public class LoginRequest {

    // Not checked as an address here: the sign-in simply finds no account for a malformed one.
    @NotBlank
    private String email;

    @NotBlank
    private String password;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}