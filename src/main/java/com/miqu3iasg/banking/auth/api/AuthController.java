package com.miqu3iasg.banking.auth.api;

import com.miqu3iasg.banking.auth.api.dto.AuthResponse;
import com.miqu3iasg.banking.auth.api.dto.LoginRequest;
import com.miqu3iasg.banking.auth.api.dto.LogoutRequest;
import com.miqu3iasg.banking.auth.api.dto.PasswordChangeRequest;
import com.miqu3iasg.banking.auth.api.dto.PasswordResetConfirmRequest;
import com.miqu3iasg.banking.auth.api.dto.PasswordResetRequest;
import com.miqu3iasg.banking.auth.api.dto.RefreshTokenRequest;
import com.miqu3iasg.banking.auth.api.dto.RegisterRequest;
import com.miqu3iasg.banking.auth.api.dto.VerifyMfaRequest;
import com.miqu3iasg.banking.auth.config.AuthProperties;
import com.miqu3iasg.banking.auth.domain.User;
import com.miqu3iasg.banking.auth.repository.UserRepository;
import com.miqu3iasg.banking.auth.security.JwtService;
import com.miqu3iasg.banking.auth.security.RefreshTokenService;
import com.miqu3iasg.banking.auth.service.AuditLogService;
import com.miqu3iasg.banking.auth.service.AuthenticationService;
import com.miqu3iasg.banking.auth.service.EmailService;
import com.miqu3iasg.banking.auth.service.HashingService;
import com.miqu3iasg.banking.auth.service.MfaChallengeService;
import com.miqu3iasg.banking.auth.service.MfaService;
import com.miqu3iasg.banking.auth.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Class AuthController. */
@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Authentication and authorization endpoints")
public class AuthController {

    /** The Authentication Service. */
    private final AuthenticationService authenticationService;

    /** The User Service. */
    private final UserService userService;

    /** The Audit Log Service. */
    private final AuditLogService auditLogService;

    /** The Hashing Service. */
    private final HashingService hashingService;

    /** The Refresh Token Service. */
    private final RefreshTokenService refreshTokenService;

    /** The Auth Properties. */
    private final AuthProperties authProperties;

    /** The Email Service. */
    private final EmailService emailService;

    /** The JWT Service. */
    private final JwtService jwtService;

    /** The MFA Service. */
    private final MfaService mfaService;

    /** The MFA Challenge Service. */
    private final MfaChallengeService mfaChallengeService;

    /** The User Repository. */
    private final UserRepository userRepository;

    @PostMapping("/register")
    @Operation(summary = "Register a new user account")
    public ResponseEntity<Map<String, Object>> register(
            @Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        User user =
                userService.createUser(
                        request.getEmail(), request.getPassword(), request.isConsentEmail());

        String verificationToken = userService.generateEmailVerificationToken(user);
        emailService.sendVerificationEmail(user.getEmail(), verificationToken, user.getId());

        String ipAddress = getClientIp(httpRequest);

        String userAgent = httpRequest.getHeader("User-Agent");

        auditLogService.logRegistration(
                user.getId(), user.getEmail(), hashingService.ipHash(ipAddress), "SUCCESS");

        log.info("User registered successfully: {}", user.getId());

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "Registration successful. Please check your email to verify your account.",
                        "userId",
                        user.getId()));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user and obtain tokens")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String ipAddress = getClientIp(httpRequest);

        String userAgent = httpRequest.getHeader("User-Agent");

        AuthenticationService.AuthenticationResult result =
                authenticationService.authenticate(
                        request.getEmail(),
                        request.getPassword(),
                        ipAddress,
                        userAgent,
                        request.getDeviceFingerprint());

        AuthResponse response =
                AuthResponse.builder()
                        .accessToken(result.accessToken())
                        .refreshToken(result.refreshTokenId())
                        .tokenType("Bearer")
                        .expiresIn(authProperties.getJwt().getAccessTokenExpirySeconds())
                        .roles(result.roles())
                        .requiresMfa(result.requiresMfa())
                        .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh access token using refresh token")
    public ResponseEntity<AuthResponse> refresh(
            @Valid @RequestBody RefreshTokenRequest request, HttpServletRequest httpRequest) {
        String ipAddress = getClientIp(httpRequest);

        String userAgent = httpRequest.getHeader("User-Agent");

        AuthenticationService.AuthenticationResult result =
                authenticationService.refreshTokens(
                        request.getRefreshToken(), ipAddress, userAgent);

        AuthResponse response =
                AuthResponse.builder()
                        .accessToken(result.accessToken())
                        .refreshToken(result.refreshTokenId())
                        .tokenType("Bearer")
                        .expiresIn(authProperties.getJwt().getAccessTokenExpirySeconds())
                        .roles(result.roles())
                        .requiresMfa(result.requiresMfa())
                        .build();

        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout and invalidate tokens")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) LogoutRequest logoutRequest,
            HttpServletRequest httpRequest) {
        String accessToken =
                authorization != null && authorization.startsWith("Bearer ")
                        ? authorization.substring(7)
                        : null;
        String refreshTokenValue = logoutRequest != null ? logoutRequest.getRefreshToken() : null;

        authenticationService.logout(accessToken, refreshTokenValue);

        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @PostMapping("/logout/all")
    @Operation(summary = "Logout from all devices")
    public ResponseEntity<Map<String, String>> logoutAll(
            @AuthenticationPrincipal(expression = "userId") String userId) {
        authenticationService.logoutAllDevices(java.util.UUID.fromString(userId));
        return ResponseEntity.ok(Map.of("message", "Logged out from all devices"));
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Request password reset")
    public ResponseEntity<Map<String, String>> requestPasswordReset(
            @Valid @RequestBody PasswordResetRequest request, HttpServletRequest httpRequest) {
        String ipAddress = getClientIp(httpRequest);

        String ipHash = hashingService.ipHash(ipAddress);

        String resetToken =
                userService.requestPasswordResetAndReturnToken(request.getEmail(), ipHash);
        if (!resetToken.isEmpty()) {
            var userOpt = userService.findByEmail(request.getEmail());
            userOpt.ifPresent(
                    user ->
                            emailService.sendPasswordResetEmail(
                                    user.getEmail(), resetToken, user.getId()));
        }

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "If an account with that email exists, a password reset link has been sent"));
    }

    @PostMapping("/password/reset/confirm")
    @Operation(summary = "Confirm password reset with token")
    public ResponseEntity<Map<String, String>> confirmPasswordReset(
            @Valid @RequestBody PasswordResetConfirmRequest request,
            HttpServletRequest httpRequest) {
        String ipAddress = getClientIp(httpRequest);

        String ipHash = hashingService.ipHash(ipAddress);

        userService.confirmPasswordReset(request.getToken(), request.getNewPassword(), ipHash);

        return ResponseEntity.ok(Map.of("message", "Password reset successful"));
    }

    @PostMapping("/password/change")
    @Operation(summary = "Change password for authenticated user")
    public ResponseEntity<Map<String, String>> changePassword(
            @Valid @RequestBody PasswordChangeRequest request,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @AuthenticationPrincipal(expression = "userId") String userId,
            HttpServletRequest httpRequest) {
        String ipAddress = getClientIp(httpRequest);

        String ipHash = hashingService.ipHash(ipAddress);

        userService.changePassword(
                java.util.UUID.fromString(userId),
                request.getCurrentPassword(),
                request.getNewPassword());

        auditLogService.logPasswordChange(java.util.UUID.fromString(userId), ipHash, "SUCCESS");

        authenticationService.revokeAllTokensForUser(
                java.util.UUID.fromString(userId), "PASSWORD_CHANGE");

        // Blacklist the current access token so it is immediately invalidated
        String accessToken =
                authorization != null && authorization.startsWith("Bearer ")
                        ? authorization.substring(7)
                        : null;
        if (accessToken != null) {
            jwtService.blacklistToken(
                    accessToken, jwtService.getRemainingTtlSeconds(accessToken));
        }

        return ResponseEntity.ok(Map.of("message", "Password changed successfully"));
    }

    @PostMapping("/mfa/verify")
    @Operation(summary = "Complete MFA TOTP challenge")
    public ResponseEntity<Map<String, String>> verifyMfa(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody VerifyMfaRequest request) {
        String accessToken =
                authorization != null && authorization.startsWith("Bearer ")
                        ? authorization.substring(7)
                        : null;

        if (accessToken == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Bearer token is required"));
        }

        if (!jwtService.validateToken(accessToken)) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Invalid or expired token"));
        }

        UUID userId = jwtService.getUserIdFromToken(accessToken);

        com.miqu3iasg.banking.auth.domain.User user =
                userRepository
                        .findByIdWithRoles(userId)
                        .orElseThrow(
                                () ->
                                        new org.springframework.security.access.AccessDeniedException(
                                                "User not found"));

        if (!user.isMfaEnabled()) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "MFA is not enabled for this user"));
        }

        boolean valid = mfaService.validateTotp(user, request.getCode());

        if (!valid) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.FORBIDDEN)
                    .body(Map.of("message", "Invalid TOTP code"));
        }

        mfaChallengeService.recordCompletedChallenge(userId);

        log.info("MFA challenge completed for user: {}", userId);

        return ResponseEntity.ok(Map.of("message", "MFA challenge completed successfully"));
    }

    @GetMapping("/me")
    @Operation(summary = "Get current user information")
    public ResponseEntity<Map<String, Object>> getCurrentUser(
            @AuthenticationPrincipal(expression = "userId") String userId) {
        return userService
                .findById(java.util.UUID.fromString(userId))
                .map(
                        user ->
                                ResponseEntity.ok(
                                        Map.<String, Object>of(
                                                "id", user.getId(),
                                                "email", user.getEmail(),
                                                "status", user.getStatus().name(),
                                                "mfaEnabled", user.isMfaEnabled())))
                .orElse(ResponseEntity.notFound().build());
    }

    private String getClientIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
