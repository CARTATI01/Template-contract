package com.bankati.user.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.bankati.user.domain.User;
import com.bankati.user.dto.TokenResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class AccessTokenService {

    public static final String PASSWORD_CHANGE_SCOPE = "PASSWORD_CHANGE_ONLY";
    public static final long ACTIVATION_CHALLENGE_SECONDS = 300;

    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] secret;
    private final ObjectMapper objectMapper;
    private final String issuer;
    private final long accessTokenSeconds;

    public AccessTokenService(
            @Value("${bankati.jwt.secret}") String secret,
            ObjectMapper objectMapper,
            @Value("${bankati.jwt.issuer}") String issuer,
            @Value("${bankati.jwt.access-token-seconds:3600}") long accessTokenSeconds) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        if (this.secret.length < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 UTF-8 bytes");
        }
        if (accessTokenSeconds < 3600 || accessTokenSeconds > 7200) {
            throw new IllegalStateException("JWT_ACCESS_TOKEN_SECONDS must be between 3600 and 7200");
        }
        this.objectMapper = objectMapper;
        this.issuer = issuer;
        this.accessTokenSeconds = accessTokenSeconds;
    }

    public TokenResponse issueLoginToken(User user) {
        boolean passwordChangeRequired = user.isMustChangePassword();
        return new TokenResponse(
                encode(user, passwordChangeRequired),
                "Bearer",
                accessTokenSeconds,
                passwordChangeRequired);
    }

    public String issueActivationChallenge(UUID userId, String otpDigest) {
        Instant now = Instant.now();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", issuer);
        claims.put("sub", userId.toString());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.plusSeconds(ACTIVATION_CHALLENGE_SECONDS).getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());
        claims.put("purpose", "EMAIL_ACTIVATION");
        claims.put("otpDigest", otpDigest);
        return encodeClaims(claims);
    }

    public ActivationChallenge verifyActivationChallenge(String challengeId) {
        try {
            Map<String, Object> claims = verifySignedClaims(challengeId);
            Instant now = Instant.now();
            Instant issuedAt = Instant.ofEpochSecond(numberClaim(claims, "iat"));
            Instant expiresAt = Instant.ofEpochSecond(numberClaim(claims, "exp"));
            if (!issuer.equals(stringClaim(claims, "iss"))
                    || !"EMAIL_ACTIVATION".equals(stringClaim(claims, "purpose"))
                    || !expiresAt.isAfter(now)
                    || issuedAt.isAfter(now.plusSeconds(60))
                    || !expiresAt.isAfter(issuedAt)
                    || expiresAt.isAfter(issuedAt.plusSeconds(ACTIVATION_CHALLENGE_SECONDS + 30))) {
                throw new JwtVerificationException();
            }
            stringClaim(claims, "jti");
            return new ActivationChallenge(
                    UUID.fromString(stringClaim(claims, "sub")),
                    stringClaim(claims, "otpDigest"));
        } catch (IOException | GeneralSecurityException | IllegalArgumentException
                 | ArithmeticException | DateTimeException exception) {
            throw new JwtVerificationException(exception);
        }
    }

    public JwtPrincipal verify(String token) {
        try {
            Map<String, Object> claims = verifySignedClaims(token);
            Instant now = Instant.now();
            Instant issuedAt = Instant.ofEpochSecond(numberClaim(claims, "iat"));
            Instant expiresAt = Instant.ofEpochSecond(numberClaim(claims, "exp"));
            if (!issuer.equals(stringClaim(claims, "iss"))
                    || !expiresAt.isAfter(now)
                    || issuedAt.isAfter(now.plusSeconds(60))
                    || !expiresAt.isAfter(issuedAt)
                    || expiresAt.isAfter(issuedAt.plusSeconds(accessTokenSeconds + 30))) {
                throw new JwtVerificationException();
            }

            UUID userId = UUID.fromString(stringClaim(claims, "sub"));
            com.bankati.user.domain.Role role =
                    com.bankati.user.domain.Role.valueOf(stringClaim(claims, "role"));
            stringClaim(claims, "jti");
            Object scopeClaim = claims.get("scope");
            if (scopeClaim != null && !(scopeClaim instanceof String)) {
                throw new JwtVerificationException();
            }
            return new JwtPrincipal(userId, role, (String) scopeClaim);
        } catch (IOException | GeneralSecurityException | IllegalArgumentException
                 | ArithmeticException | DateTimeException exception) {
            throw new JwtVerificationException(exception);
        }
    }

    private String encode(User user, boolean passwordChangeOnly) {
        Instant now = Instant.now();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", issuer);
        claims.put("sub", user.getId().toString());
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", now.plusSeconds(accessTokenSeconds).getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());
        claims.put("role", user.getRole().name());
        if (passwordChangeOnly) {
            claims.put("scope", PASSWORD_CHANGE_SCOPE);
        }
        return encodeClaims(claims);
    }

    private String encodeClaims(Map<String, Object> claims) {
        try {
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            String encodedHeader = BASE64_URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedClaims = BASE64_URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(claims));
            String signingInput = encodedHeader + "." + encodedClaims;
            return signingInput + "." + BASE64_URL_ENCODER.encodeToString(sign(signingInput));
        } catch (IOException | GeneralSecurityException exception) {
            throw new IllegalStateException("Unable to sign JWT", exception);
        }
    }

    private Map<String, Object> verifySignedClaims(String token)
            throws IOException, GeneralSecurityException {
        if (token == null || token.length() > 8192) {
            throw new JwtVerificationException();
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3) {
            throw new JwtVerificationException();
        }
        Map<String, Object> header = readJson(parts[0]);
        Map<String, Object> claims = readJson(parts[1]);
        byte[] providedSignature = BASE64_URL_DECODER.decode(parts[2]);
        if (!"HS256".equals(header.get("alg"))
                || !"JWT".equals(header.get("typ"))
                || !java.security.MessageDigest.isEqual(sign(parts[0] + "." + parts[1]), providedSignature)) {
            throw new JwtVerificationException();
        }
        return claims;
    }

    private byte[] sign(String signingInput) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
        return mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII));
    }

    private Map<String, Object> readJson(String encoded) throws IOException {
        return objectMapper.readValue(
                BASE64_URL_DECODER.decode(encoded),
                new TypeReference<>() { });
    }

    private static String stringClaim(Map<String, Object> claims, String key) {
        Object value = claims.get(key);
        if (!(value instanceof String text) || text.isBlank()) {
            throw new JwtVerificationException();
        }
        return text;
    }

    private static long numberClaim(Map<String, Object> claims, String key) {
        Object value = claims.get(key);
        if (!(value instanceof Number number)) {
            throw new JwtVerificationException();
        }
        return number.longValue();
    }

    public record ActivationChallenge(UUID userId, String otpDigest) {
    }
}
