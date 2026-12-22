package kr.co.isajjim.global.security.token;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.config.properties.JwtProperties;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.auth.CustomUserDetailsService;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import static kr.co.isajjim.global.common.Constants.*;

@Component
public class JwtProvider {

    private static final String ISSUER = "isajjim";
    private static final int MAX_TOKEN_LENGTH = 4096;
    private final JwtProperties properties;
    private final SecretKey key;
    private final JwtParser parser;
    private final CustomUserDetailsService users;
    private final RefreshTokenService sessions;

    JwtProvider(JwtProperties properties, CustomUserDetailsService users, RefreshTokenService sessions) {
        this.properties = properties;
        this.users = users;
        this.sessions = sessions;
        byte[] secret = properties.secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32 || !StringUtils.hasText(properties.secret())) {
            throw new IllegalArgumentException("JWT_SECRET은 32바이트 이상의 임의 값이어야 합니다.");
        }
        this.key = new SecretKeySpec(secret, "HmacSHA256");
        this.parser = Jwts.parser().verifyWith(key).requireIssuer(ISSUER)
                .sig().clear().add(Jwts.SIG.HS256).and().build();
    }

    public Token issueToken(Long userId, Role role) {
        Instant now = Instant.now();
        Instant expiresAt = refreshExpiry(now);
        String sessionId = UUID.randomUUID().toString();
        Token pair = issuePair(userId, role, sessionId, now, expiresAt);
        sessions.create(userId, sessionId, expiresAt);
        return pair;
    }

    public TokenResponse reissueTokens(String refreshToken) {
        Claims claims = parse(refreshToken, CLAIM_VALUE_REFRESH_TOKEN);
        CustomUserDetails user = loadUser(claims);
        Instant now = Instant.now();
        Instant expiresAt = claims.getExpiration().toInstant();
        Duration threshold = Duration.ofDays(properties.refreshToken().reissueLimitDays());
        if (Duration.between(now, expiresAt).compareTo(threshold) <= 0) {
            expiresAt = refreshExpiry(now);
        }
        // 매번 교체하되 기존 연장 기준에 도달할 때만 만료일을 늘린다.
        String next = UUID.randomUUID().toString();
        Token pair = issuePair(user.userId(), user.role(), next, now, expiresAt);
        if (!sessions.rotate(user.userId(), claims.getId(), next, expiresAt)) {
            throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
        }
        return new TokenResponse(user.userId(), pair.accessToken(), pair.refreshToken());
    }

    public Authentication getAuthentication(String token) {
        Claims claims = parse(token, CLAIM_VALUE_ACCESS_TOKEN);
        if (!sessions.isActive(Long.valueOf(claims.getSubject()), claims.getId())) {
            throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
        }
        CustomUserDetails user = loadUser(claims).withSession(claims.getId(), claims.getExpiration().toInstant());
        return UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
    }

    public boolean isActive(CustomUserDetails user) {
        return user.expiresAt() != null && user.expiresAt().isAfter(Instant.now())
                && sessions.isActive(user.userId(), user.sessionId());
    }

    public void revoke(CustomUserDetails user) {
        sessions.revoke(user.userId(), user.sessionId());
    }

    private CustomUserDetails loadUser(Claims claims) {
        try {
            return users.loadUserByUsername(claims.getSubject());
        } catch (UsernameNotFoundException ex) {
            throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
        }
    }

    private Token issuePair(Long userId, Role role, String sessionId, Instant now, Instant refreshExpiry) {
        Instant accessExpiry = now.plusMillis(properties.accessToken().expirationTime());
        return new Token(
                sign(userId, role, sessionId, CLAIM_VALUE_ACCESS_TOKEN, now,
                        accessExpiry.isAfter(refreshExpiry) ? refreshExpiry : accessExpiry),
                sign(userId, role, sessionId, CLAIM_VALUE_REFRESH_TOKEN, now, refreshExpiry)
        );
    }

    private Instant refreshExpiry(Instant now) {
        return now.plusMillis(properties.refreshToken().expirationTime()).truncatedTo(ChronoUnit.SECONDS);
    }

    private String sign(Long userId, Role role, String sessionId, String type, Instant now, Instant expiry) {
        return Jwts.builder()
                .issuer(ISSUER).subject(userId.toString()).id(sessionId)
                .claim(CLAIM_NAME_TOKEN_TYPE, type).claim(CLAIM_NAME_ROLE, role.getKey())
                .issuedAt(Date.from(now)).expiration(Date.from(expiry))
                .signWith(key, Jwts.SIG.HS256).compact();
    }

    private Claims parse(String token, String expectedType) {
        if (!StringUtils.hasText(token) || token.length() > MAX_TOKEN_LENGTH) {
            throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
        }
        try {
            Claims claims = parser.parseSignedClaims(token).getPayload();
            if (!expectedType.equals(claims.get(CLAIM_NAME_TOKEN_TYPE)) || claims.getExpiration() == null
                    || !StringUtils.hasText(claims.getId()) || Long.parseLong(claims.getSubject()) <= 0) {
                throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
            }
            return claims;
        } catch (ExpiredJwtException ex) {
            throw new BaseException(ResponseCode.EXPIRED_JWT_TOKEN);
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
        }
    }
}
