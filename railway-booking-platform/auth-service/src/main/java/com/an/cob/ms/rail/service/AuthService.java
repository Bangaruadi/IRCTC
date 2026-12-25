package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.config.JwtProperties;
import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.LoginOtp;
import com.an.cob.ms.rail.entity.RefreshToken;
import com.an.cob.ms.rail.entity.UserCredential;
import com.an.cob.ms.rail.repository.LoginOtpRepository;
import com.an.cob.ms.rail.repository.RefreshTokenRepository;
import com.an.cob.ms.rail.repository.UserCredentialRepository;
import com.nimbusds.jwt.SignedJWT;
import io.jsonwebtoken.JwtException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Log4j2
public class AuthService {

    @Value("${app.security.access-token-blacklist-prefix:blacklist:at:}")
    private String accessTokenBlacklistPrefix;

    @Value("${app.security.refresh-family-blacklist-prefix:blacklist:rt_family:}")
    private String refreshFamilyBlacklistPrefix;

    @Value("${app.security.user-blacklist-prefix:blacklist:user:}")
    private String userBlacklistPrefix;

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_MINUTES = 15;
    private static final long OTP_TTL_SECONDS = 300;
    private static final int OTP_RATE_LIMIT_MAX_REQUESTS = 5;
    private static final long OTP_RATE_LIMIT_WINDOW_MINUTES = 15;
    private static final Random OTP_RANDOM = new Random();
    private static final String refreshFamilyBlacklistPrefix1 = "blacklist:rt_family:";

    private static final String DUMMY_PASSWORD_HASH =
            "$2a$12$VWRsJq8GH5nP3A43LU07beQfBJ8MfgQ4RQ8dyBaQ8QRq0V5tQhDU2";

    private final StringRedisTemplate redisTemplate;
    private final UserCredentialRepository repository;
    private final LoginOtpRepository loginOtpRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProperties jwtProperties;
    private final JwtService jwtService;
    private final UserEventProducer userEventProducer;

    @Transactional
    public UserInfoResponse register(RegisterRequest request) {
        String normalizedUsername = normalizeUsername(request.username());
        String normalizedEmail = normalizeEmail(request.email());
        String normalizedMobile = normalizeMobile(request.mobile());

        if (repository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("Username already exists");
        }
        if (repository.existsByMobile(normalizedMobile)) {
            throw new IllegalArgumentException("Mobile already exists");
        }

        UserCredential newUser = UserCredential.newUser(
                normalizedUsername,
                normalizedEmail,
                normalizedMobile,
                passwordEncoder.encode(request.password())
        );

        try {
            UserCredential user = repository.save(newUser);
            userEventProducer.publishUserRegistered(user.getPublicId(), user.getUsername(), user.getEmail(), user.getMobile());
            return new UserInfoResponse(
                    user.getId(),
                    user.getUsername(),
                    user.getEmail(),
                    user.getMobile(),
                    user.getRole().name()
            );
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalArgumentException("Registration could not be completed");
        }
    }

    @Transactional
    public SendOtpResponse sendOtp(SendOtpRequest request) {
        String normalizedMobile = normalizeMobile(request.mobile());

        if (!repository.existsByMobile(normalizedMobile)) {
            throw new IllegalArgumentException("No user is registered with this mobile");
        }

        Instant now = Instant.now();
        long requestCountInWindow = loginOtpRepository.countByMobileAndCreatedAtAfter(
                normalizedMobile,
                now.minus(OTP_RATE_LIMIT_WINDOW_MINUTES, ChronoUnit.MINUTES)
        );

        if (requestCountInWindow >= OTP_RATE_LIMIT_MAX_REQUESTS) {
            throw new IllegalArgumentException(
                    "OTP request limit exceeded. Try again after 15 minutes"
            );
        }

        loginOtpRepository.deleteByExpiresAtBefore(now);
        loginOtpRepository.consumeActiveOtps(normalizedMobile);

        String otp = generateOtp();
        LoginOtp otpEntry = LoginOtp.issue(
                normalizedMobile,
                hashToken(otp),
                now.plusSeconds(OTP_TTL_SECONDS)
        );
        loginOtpRepository.save(otpEntry);

        return new SendOtpResponse("OTP generated", OTP_TTL_SECONDS, otp);
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        String normalizedUsername = normalizeUsername(request.username());
        String normalizedMobile = normalizeMobile(request.mobile());

        Optional<UserCredential> candidate = repository.findByUsername(normalizedUsername)
                .or(() -> repository.findByEmail(normalizedUsername));

        String passwordHash = candidate.map(UserCredential::getPasswordHash)
                .orElse(DUMMY_PASSWORD_HASH);

        boolean passwordMatches = passwordEncoder.matches(request.password(), passwordHash);

        if (candidate.isEmpty()
                || !passwordMatches
                || !normalizedMobile.equals(candidate.get().getMobile())) {
            candidate.ifPresent(this::recordFailedAttempt);
            throw new BadCredentialsException("Invalid credentials");
        }

        UserCredential user = candidate.get();
        assertAccountUsable(user);

        try {
            verifyOtp(normalizedMobile, request.otp());
        } catch (BadCredentialsException ex) {
            recordFailedAttempt(user);
            throw ex;
        }

        user.markLoginSuccess(Instant.now());
        repository.save(user);

        String accessToken = jwtService.createAccessToken(
                user.getPublicId(),
                user.getEmail(),
                List.of(user.getRole().name())
        );

        JwtService.RefreshTokenPayload refreshPayload = jwtService.createRefreshToken(
                user.getPublicId(),
                user.getEmail(),
                UUID.randomUUID().toString()
        );

        persistRefreshToken(user, refreshPayload);

        return new TokenResponse(
                accessToken,
                refreshPayload.token(),
                expiresInSeconds(),
                "Bearer"
        );
    }

    @Transactional
    public TokenResponse refresh(RefreshRequest request) throws ParseException {
        SignedJWT refreshJwt = SignedJWT.parse(request.refreshToken());
        String rtFamilyCacheKey = getString(refreshJwt);
        String familyId = rtFamilyCacheKey.startsWith(refreshFamilyBlacklistPrefix)
                ? rtFamilyCacheKey.substring(refreshFamilyBlacklistPrefix.length())
                : rtFamilyCacheKey;
        String userId = refreshJwt.getJWTClaimsSet().getSubject();

        Boolean isBlacklisted = redisTemplate.hasKey(rtFamilyCacheKey);
        List<RefreshToken> revokedTokens = refreshTokenRepository.findByFamilyId(familyId)
                .stream()
                .filter(RefreshToken::isRevoked)
                .toList();

        if (Boolean.TRUE.equals(isBlacklisted) || !revokedTokens.isEmpty()) {
            throw new JwtException("This session/token family has been revoked. Please log in again.");
        }

        JwtService.RefreshTokenClaims claims =
                jwtService.parseAndValidateRefreshToken(request.refreshToken());

        RefreshToken storedToken = refreshTokenRepository.findByTokenId(claims.tokenId())
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (!storedToken.isUsableAt(Instant.now())) {
            throw new BadCredentialsException("Refresh token is expired or revoked");
        }

        if (!hashToken(request.refreshToken()).equals(storedToken.getTokenHash())) {
            revokeFamily(storedToken.getFamilyId());
            throw new BadCredentialsException("Invalid refresh token");
        }

        UserCredential user = repository.findByPublicId(claims.subject())
                .orElseThrow(() -> new EntityNotFoundException("User not found"));

        assertAccountUsable(user);

        storedToken.revoke();
        refreshTokenRepository.save(storedToken);

        String accessToken = jwtService.createAccessToken(
                userId,
                user.getEmail(),
                List.of(user.getRole().name())
        );

        JwtService.RefreshTokenPayload rotatedRefresh = jwtService.createRefreshToken(
                userId,
                user.getEmail(),
                storedToken.getFamilyId()
        );

        persistRefreshToken(user, rotatedRefresh);

        return new TokenResponse(
                accessToken,
                rotatedRefresh.token(),
                expiresInSeconds(),
                "Bearer"
        );
    }

    public void logout(String authorizationHeader, RefreshRequest request) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new IllegalArgumentException("Invalid Authorization header");
        }

        String accessToken = authorizationHeader.substring(7);

        try {
            // 1. Blacklist the Access Token JTI
            SignedJWT accessJwt = SignedJWT.parse(accessToken);
            String accessJti = accessJwt.getJWTClaimsSet().getJWTID();
            Date accessExp = accessJwt.getJWTClaimsSet().getExpirationTime();
            long accessRemainingMillis = accessExp.getTime() - System.currentTimeMillis();

            if (accessRemainingMillis > 0) {
                String atCacheKey = accessTokenBlacklistPrefix + accessJti;
                redisTemplate.opsForValue().set(
                        atCacheKey,
                        "revoked",
                        Duration.ofMillis(accessRemainingMillis)
                );
                log.info(
                        "Access Token JTI [{}] blacklisted for {} ms",
                        accessJti,
                        accessRemainingMillis
                );
            }

            // 2. Blacklist the Refresh Token Family
            SignedJWT refreshJwt = SignedJWT.parse(request.refreshToken());
            JwtService.RefreshTokenClaims claims =
                    jwtService.parseAndValidateRefreshToken(request.refreshToken());

            refreshTokenRepository.findByTokenId(claims.tokenId())
                    .ifPresent(token -> {
                        token.revoke();
                        refreshTokenRepository.save(token);
                    });

            String familyId = refreshJwt.getJWTClaimsSet().getStringClaim("family_id");
            Date refreshExp = refreshJwt.getJWTClaimsSet().getExpirationTime();

            if (familyId != null && refreshExp != null) {
                long refreshRemainingMillis = refreshExp.getTime() - System.currentTimeMillis();
                if (refreshRemainingMillis > 0) {
                    String rtFamilyCacheKey = refreshFamilyBlacklistPrefix + familyId;
                    redisTemplate.opsForValue().set(
                            rtFamilyCacheKey,
                            "revoked",
                            Duration.ofMillis(refreshRemainingMillis)
                    );
                    log.info(
                            "Refresh Token Family [{}] blacklisted for {} ms",
                            familyId,
                            refreshRemainingMillis
                    );
                }
            }
        } catch (Exception e) {
            log.error("Redis-only logout execution failed", e);
            throw new SecurityException("Unable to process logout", e);
        }
    }

    public Map<String, Object> me(String token) {
        return jwtService.validateAccessToken(token);
    }

    /**
     * Synchronizes contact details (email, mobile) in authdb when user-service emits UserProfileUpdated.
     * Enforces active-account guard, format validation, uniqueness checks, and old-mobile OTP invalidation.
     */
    @Transactional
    public void syncUserProfileUpdated(UserProfileUpdatedEvent event) {
        if (event == null || event.userId() == null || event.userId().isBlank()) {
            log.warn("Ignoring UserProfileUpdated event with missing userId");
            return;
        }

        Optional<UserCredential> userOpt = repository.findByPublicId(event.userId());
        if (userOpt.isEmpty()) {
            log.warn("No UserCredential found for userId={} while processing UserProfileUpdated; skipping",
                    event.userId());
            return;
        }

        UserCredential user = userOpt.get();
        if (!user.isEnabled()) {
            log.warn("Skipping UserProfileUpdated for deactivated userId={}", event.userId());
            return;
        }

        String candidateEmail = normalizeEmail(event.email());
        String candidateMobile = normalizeMobile(event.mobile());

        String emailToApply = null;
        if (candidateEmail != null && !candidateEmail.equals(user.getEmail())) {
            if (candidateEmail.length() > 160 || !candidateEmail.matches("^[\\w.+\\-]+@[\\w\\-]+(\\.[\\w\\-]+)+$")) {
                log.warn("Invalid email format in UserProfileUpdated for userId={}; skipping email update",
                        event.userId());
            } else if (repository.existsByEmailAndPublicIdNot(candidateEmail, user.getPublicId())) {
                log.error("Email conflict in authdb while syncing UserProfileUpdated for userId={}; skipping email update",
                        event.userId());
            } else {
                emailToApply = candidateEmail;
            }
        }

        String previousMobile = user.getMobile();
        String mobileToApply = null;
        if (candidateMobile != null && !candidateMobile.equals(previousMobile)) {
            if (!candidateMobile.matches("^[0-9]{10}$")) {
                log.warn("Invalid mobile format in UserProfileUpdated for userId={}; skipping mobile update",
                        event.userId());
            } else if (repository.existsByMobileAndPublicIdNot(candidateMobile, user.getPublicId())) {
                log.error("Mobile conflict in authdb while syncing UserProfileUpdated for userId={}; skipping mobile update",
                        event.userId());
            } else {
                mobileToApply = candidateMobile;
            }
        }

        if (emailToApply == null && mobileToApply == null) {
            log.debug("No credential contact changes required for userId={}", event.userId());
            return;
        }

        user.updateContactDetails(emailToApply, mobileToApply);
        repository.save(user);

        if (mobileToApply != null && previousMobile != null && !previousMobile.isBlank()) {
            loginOtpRepository.consumeActiveOtps(previousMobile);
            log.info("Invalidated active OTPs for previous mobile of userId={} after mobile change", event.userId());
        }

        log.info("Synchronized UserCredential for userId={} (emailUpdated={}, mobileUpdated={})",
                event.userId(), emailToApply != null, mobileToApply != null);
    }

    /**
     * Deactivates a user's credentials in authdb when user-service emits UserAccountDeactivated.
     * Banking-grade invalidation:
     * 1. Marks UserCredential.enabled = false (blocks future login, OTP generation, and token refresh).
     * 2. Invalidates all active OTPs for the user's mobile.
     * 3. Revokes all active RefreshToken rows in DB and blacklists their token families in Redis.
     */
    @Transactional
    public void deactivateAccountFromEvent(UserAccountDeactivatedEvent event) {
        if (event == null || event.userId() == null || event.userId().isBlank()) {
            log.warn("Ignoring UserAccountDeactivated event with missing userId");
            return;
        }

        Optional<UserCredential> userOpt = repository.findByPublicId(event.userId());
        if (userOpt.isEmpty()) {
            log.warn("No UserCredential found for userId={} while processing UserAccountDeactivated; skipping",
                    event.userId());
            return;
        }

        UserCredential user = userOpt.get();
        if (user.isEnabled()) {
            user.deactivated();
            repository.save(user);
        } else {
            log.info("UserCredential for userId={} is already deactivated; ensuring sessions are revoked",
                    event.userId());
        }

        if (user.getMobile() != null && !user.getMobile().isBlank()) {
            loginOtpRepository.consumeActiveOtps(user.getMobile());
        }

        //Immediately invalidate ALL Active stateless access tokens for this user across all devices
        blacklistUserAccessTokensSafely(user.getPublicId(),Instant.now());

        List<RefreshToken> activeTokens = refreshTokenRepository.findByUserAndRevokedFalse(user);
        if (!activeTokens.isEmpty()) {
            Instant now = Instant.now();
            activeTokens.forEach(RefreshToken::revoke);
            refreshTokenRepository.saveAll(activeTokens);

            activeTokens.stream()
                    .filter(t -> t.getFamilyId() != null && t.getExpiresAt() != null && t.getExpiresAt().isAfter(now))
                    .collect(java.util.stream.Collectors.toMap(
                            RefreshToken::getFamilyId,
                            RefreshToken::getExpiresAt,
                            (a, b) -> a.isAfter(b) ? a : b
                    ))
                    .forEach((familyId, expiresAt) -> blacklistRefreshFamilySafely(familyId, expiresAt, now));
        }

        log.info("Deactivated UserCredential for userId={} (revokedRefreshTokens={}, reason={})",
                event.userId(), activeTokens.size(), event.reason());
    }

    private void blacklistRefreshFamilySafely(String familyId, Instant expiresAt, Instant now) {
        try {
            long remainingMillis = Duration.between(now, expiresAt).toMillis();
            if (remainingMillis <= 0) {
                return;
            }
            String rfFamilyCacheKey = refreshFamilyBlacklistPrefix + familyId;
            redisTemplate.opsForValue().set(rfFamilyCacheKey, "revoked", Duration.ofMillis(remainingMillis));
            log.info("Blacklisted refresh token family {} in Redis for {} ms due to account deactivation",
                    familyId, remainingMillis);
        } catch (Exception ex) {
            log.warn("Failed to blacklist refresh token family {} in Redis during deactivation", familyId, ex);
        }
    }

    private void blacklistUserAccessTokensSafely(String userId,Instant revokedAt){
        try{
            long ttlMs = jwtProperties.expirationMs();
            if(ttlMs <= 0 ){
                return;
            }
            String userCacheKey = userBlacklistPrefix + userId;
            redisTemplate.opsForValue().set(userCacheKey,String.valueOf(revokedAt.getEpochSecond()),Duration.ofMillis(ttlMs));
            log.info("Blacklisted all active access tokens for userId  = {}",userId);
        } catch (Exception e) {
            log.warn("Failed to blacklist accesstokens will deactivating the user {}",userId);
        }
    }


    private static String getString(SignedJWT refreshJwt) throws ParseException {
        String familyId = refreshJwt.getJWTClaimsSet().getStringClaim("family_id");
        if (familyId == null) {
            throw new JwtException("Malformed refresh token (missing family_id)");
        }
        return refreshFamilyBlacklistPrefix1 + familyId;
    }

    private void assertAccountUsable(UserCredential user) {
        Instant now = Instant.now();
        if (!user.isEnabled()) {
            throw new BadCredentialsException("Account is disabled");
        }
        if (user.isLockedAt(now)) {
            throw new BadCredentialsException("Account is temporarily locked");
        }
    }

    private void recordFailedAttempt(UserCredential user) {
        user.recordFailedAttempt(
                MAX_FAILED_ATTEMPTS,
                Instant.now().plus(LOCK_MINUTES, ChronoUnit.MINUTES)
        );
        repository.save(user);
    }

    private void persistRefreshToken(UserCredential user, JwtService.RefreshTokenPayload payload) {
        RefreshToken refreshToken = RefreshToken.active(
                user,
                payload.tokenId(),
                hashToken(payload.token()),
                payload.expiresAt(),
                payload.familyId()
        );
        refreshTokenRepository.save(refreshToken);
    }

    private void revokeFamily(String familyId) {
        List<RefreshToken> familyTokens = refreshTokenRepository.findByFamilyId(familyId);
        familyTokens.forEach(RefreshToken::revoke);
        refreshTokenRepository.saveAll(familyTokens);
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase();
    }

    private String normalizeMobile(String mobile) {
        return mobile == null ? "" : mobile.trim();
    }

    private long expiresInSeconds() {
        return jwtProperties.expirationMs() / 1000L;
    }

    private String hashToken(String token) {
        if (token == null) {
            return "";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private void verifyOtp(String mobile, String otp) {
        LoginOtp storedOtp = loginOtpRepository
                .findFirstByMobileAndConsumedFalseOrderByCreatedAtDesc(mobile)
                .orElseThrow(() -> new BadCredentialsException("OTP not found or expired"));

        if (!storedOtp.isUsableAt(Instant.now())
                || !hashToken(otp).equals(storedOtp.getOtpHash())) {
            throw new BadCredentialsException("Invalid or expired OTP");
        }

        storedOtp.consume();
        loginOtpRepository.save(storedOtp);
    }

    private String generateOtp() {
        int value = OTP_RANDOM.nextInt(1_000_000);
        return String.format("%06d", value);
    }
}
