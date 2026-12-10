package org.crochet.auth.service;

import jakarta.servlet.http.HttpServletRequest;
import org.crochet.auth.dto.LoginRequest;
import org.crochet.auth.dto.PasswordResetRequest;
import org.crochet.auth.dto.SignUpRequest;
import org.crochet.auth.dto.AuthResponse;
import org.crochet.auth.dto.TokenResponse;

public interface AuthService {
    AuthResponse authenticateUser(LoginRequest loginRequest);

    void registerUser(SignUpRequest signUpRequest);

    void resendVerificationEmail(String email);

    void confirmToken(String token);

    void resetPasswordLink(String email);

    void resetPassword(String token, PasswordResetRequest passwordResetRequest);

    TokenResponse refreshToken(String refreshToken);

    void logout(HttpServletRequest request, String refreshToken);

    void logoutAll(HttpServletRequest request);

    AuthResponse getCurrentUser(HttpServletRequest request);
}
