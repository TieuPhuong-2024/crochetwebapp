package org.crochet.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.crochet.common.enums.ResultCode;
import org.crochet.auth.dto.LoginRequest;
import org.crochet.auth.dto.PasswordResetRequest;
import org.crochet.auth.dto.RefreshTokenRequest;
import org.crochet.auth.dto.SignUpRequest;
import org.crochet.auth.dto.AuthResponse;
import org.crochet.common.dto.ResponseData;
import org.crochet.auth.dto.TokenResponse;
import org.crochet.auth.service.AuthService;
import org.crochet.auth.service.EmailVerificationService;
import org.crochet.auth.service.PasswordResetService;
import org.crochet.common.util.ResponseUtil;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;
    private final EmailVerificationService emailVerificationService;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService authService,
                          EmailVerificationService emailVerificationService,
                          PasswordResetService passwordResetService) {
        this.authService = authService;
        this.emailVerificationService = emailVerificationService;
        this.passwordResetService = passwordResetService;
    }

    @Operation(summary = "Authenticate user")
    @ApiResponse(responseCode = "200",
            description = "Authentication successful",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = AuthResponse.class)))
    @ResponseStatus(HttpStatus.OK)
    @PostMapping("/login")
    public ResponseData<AuthResponse> authenticateUser(@Valid @RequestBody LoginRequest loginRequest) {
        AuthResponse authResponse = authService.authenticateUser(loginRequest);
        return ResponseUtil.success(authResponse);
    }

    @Operation(summary = "Register user")
    @ApiResponse(responseCode = "201",
            description = "Registration successful",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class)))
    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping("/signup")
    public ResponseData<String> registerUser(@Valid @RequestBody SignUpRequest signUpRequest) {
        var normalizedRequest = new SignUpRequest(
                signUpRequest.name(),
                signUpRequest.email().toLowerCase(),
                signUpRequest.password());
        authService.registerUser(normalizedRequest);
        return ResponseUtil.success(HttpStatus.CREATED, ResultCode.MSG_USER_REGISTER_SUCCESS.message());
    }

    @Operation(summary = "Confirm user registration")
    @ApiResponse(responseCode = "200",
            description = "Confirmation successful",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class)))
    @ResponseStatus(HttpStatus.OK)
    @GetMapping(path = "/confirm")
    public ResponseData<String> confirm(@RequestParam("token") String token) {
        emailVerificationService.confirmToken(token);
        return ResponseUtil.success(ResultCode.MSG_SUCCESSFUL_CONFIRMATION.message());
    }

    @Operation(summary = "Resend email verification")
    @ApiResponse(responseCode = "200",
            description = "Email verification resent successfully",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class)))
    @GetMapping("/resend-verification-email")
    public ResponseData<String> resendVerificationEmail(@RequestParam("email") String email) {
        emailVerificationService.resendVerificationEmail(email);
        return ResponseUtil.success(ResultCode.MSG_RESEND_SUCCESS.message());
    }

    @Operation(summary = "Request password reset link")
    @ApiResponse(responseCode = "200",
            description = "Password reset link sent successfully",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class)))
    @ResponseStatus(HttpStatus.OK)
    @GetMapping("/password-reset-request")
    public ResponseData<String> resetPasswordRequest(@RequestParam("email") String email) {
        passwordResetService.resetPasswordLink(email);
        return ResponseUtil.success(ResultCode.MSG_RESET_PASSWORD_SUCCESS.message());
    }

    @Operation(summary = "Reset password")
    @ApiResponse(responseCode = "200",
            description = "Password reset successful",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class)))
    @ResponseStatus(HttpStatus.OK)
    @PostMapping("/reset-password")
    public ResponseData<String> resetPassword(@RequestParam("passwordResetToken") String passwordResetToken,
                                              @Valid @RequestBody PasswordResetRequest passwordResetRequest) {
        passwordResetService.resetPassword(passwordResetToken, passwordResetRequest);
        return ResponseUtil.success(ResultCode.MSG_RESET_PASSWORD_SUCCESS.message());
    }

    @Operation(summary = "Refresh access token")
    @ApiResponse(responseCode = "200",
            description = "Access token refreshed successfully",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = TokenResponse.class)))
    @ResponseStatus(HttpStatus.OK)
    @PostMapping("/refresh-token")
    public ResponseData<TokenResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest refreshTokenRequest) {
        var tokenResponse = authService.refreshToken(refreshTokenRequest.refreshToken());
        return ResponseUtil.success(tokenResponse);
    }

    @Operation(summary = "Logout")
    @ApiResponse(responseCode = "200",
            description = "Logout successful",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class)))
    @ResponseStatus(HttpStatus.OK)
    @PostMapping("/logout")
    public ResponseData<String> logout(HttpServletRequest request,
                                       @Valid @RequestBody RefreshTokenRequest refreshTokenRequest) {
        authService.logout(request, refreshTokenRequest.refreshToken());
        return ResponseUtil.success(ResultCode.MSG_LOGOUT_SUCCESS.message());
    }

    @Operation(summary = "Logout all devices")
    @ApiResponse(responseCode = "200",
            description = "Logout successful",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = String.class)))
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/logout-all")
    public ResponseData<String> logoutAll(HttpServletRequest request) {
        authService.logoutAll(request);
        return ResponseUtil.success(ResultCode.MSG_LOGOUT_SUCCESS.message());
    }

    @Operation(summary = "Get current authenticated user")
    @ApiResponse(responseCode = "200",
            description = "Current user profile",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = AuthResponse.class)))
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/me")
    public ResponseData<AuthResponse> getCurrentUser(HttpServletRequest request) {
        return ResponseUtil.success(authService.getCurrentUser(request));
    }
}
