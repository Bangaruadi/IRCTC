package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class JwtService {

    public static final String TOKEN_TYPE_CLAIM = "typ";
    public static final String ACCESS_TOKEN_TYPE = "access";
    public static final String REFRESH_TOKEN_TYPE = "refresh";
    public static final String TOKEN_ID_CLAIM = "jti";

    private final JwtProperties properties;
    private final SecretKey secretKey;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        this.secretKey = Keys.hmacShaKeyFor(
                properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public String createAccessToken(
            String subject,
            String email,
            List<String> roles) {

        Instant now = Instant.now();
        Instant exp = now.plusMillis(properties.expirationMs());
        String tokenId = UUID.randomUUID().toString();
        List<String> listRoles = roles.stream().map(r -> "ROLE_" + r).toList();
        return Jwts.builder()
                .issuer(properties.issuer())
                .audience().add(properties.audience()).and()
                .subject(subject)
                .id(tokenId)
                .claim("email", email)
                .claim("roles", listRoles)
                .claim(TOKEN_TYPE_CLAIM, ACCESS_TOKEN_TYPE)
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(secretKey, Jwts.SIG.HS512)
                .compact();
    }

    public RefreshTokenPayload createRefreshToken(
            String subject,
            String email,
            String familyId) {

        Instant now = Instant.now();
        Instant exp = now.plusMillis(properties.refreshExpirationMs());
        String tokenId = UUID.randomUUID().toString();

        String token = Jwts.builder()
                .issuer(properties.issuer())
                .audience().add(properties.audience()).and()
                .subject(subject)
                .id(tokenId)
                .claim("email", email)
                .claim(TOKEN_TYPE_CLAIM, REFRESH_TOKEN_TYPE)
                .claim(TOKEN_ID_CLAIM, tokenId)
                .claim("family_id", familyId)
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(secretKey, Jwts.SIG.HS512)
                .compact();

        return new RefreshTokenPayload(
                token,
                tokenId,
                exp,
                familyId
        );
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(properties.issuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public RefreshTokenClaims parseAndValidateRefreshToken(String token) {
        Claims claims = parse(token);

        Set<String> audience = claims.getAudience();
        if (audience == null || !audience.contains(properties.audience())) {
            throw new JwtException("Invalid audience");
        }

        String tokenType = claims.get(TOKEN_TYPE_CLAIM, String.class);
        if (!REFRESH_TOKEN_TYPE.equals(tokenType)) {
            throw new JwtException("Invalid token type");
        }

        String tokenId = claims.get(TOKEN_ID_CLAIM, String.class);
        if (tokenId == null || tokenId.isBlank()) {
            throw new JwtException("Missing token identifier");
        }

        return new RefreshTokenClaims(
                claims.getSubject(),
                tokenId,
                claims.get("family_id", String.class),
                claims.getExpiration().toInstant()
        );
    }

    public Map<String, Object> validateAccessToken(String token) {
        Claims claims = parse(token);

        Set<String> audience = claims.getAudience();
        if (audience == null || !audience.contains(properties.audience())) {
            throw new JwtException("Invalid audience");
        }

        if (!ACCESS_TOKEN_TYPE.equals(claims.get(TOKEN_TYPE_CLAIM, String.class))) {
            throw new JwtException("Not an access token");
        }

        List<?> rawRoles = claims.get("roles", List.class);
        List<String> roles = rawRoles == null
                ? List.of()
                : rawRoles.stream().map(String::valueOf).toList();

        return Map.of(
                "subject", claims.getSubject(),
                "email", claims.get("email", String.class),
                "roles", roles
        );
    }

    public record RefreshTokenPayload(
            String token,
            String tokenId,
            Instant expiresAt,
            String familyId
    ) {}

    public record RefreshTokenClaims(
            String subject,
            String tokenId,
            String familyId,
            Instant expiresAt
    ) {}
}
