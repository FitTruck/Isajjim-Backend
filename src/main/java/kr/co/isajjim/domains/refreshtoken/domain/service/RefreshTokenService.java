package kr.co.isajjim.domains.refreshtoken.domain.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class RefreshTokenService {

    // 사용자별로 임의 세션 ID와 만료 시각만 저장한다. 토큰 교체와 TTL 갱신은 하나의 연산이다.
    private static final DefaultRedisScript<Long> SAVE = new DefaultRedisScript<>("""
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            if ARGV[2] ~= '' and redis.call('ZREM', KEYS[1], ARGV[2]) == 0 then
                return 0
            end
            local surplus = redis.call('ZCARD', KEYS[1]) - tonumber(ARGV[5])
            if surplus >= 0 then
                redis.call('ZREMRANGEBYRANK', KEYS[1], 0, surplus)
            end
            redis.call('ZADD', KEYS[1], ARGV[4], ARGV[3])
            local last = redis.call('ZREVRANGE', KEYS[1], 0, 0, 'WITHSCORES')
            redis.call('PEXPIREAT', KEYS[1], last[2])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final int maxSessions;

    public RefreshTokenService(StringRedisTemplate redis, @Value("${limits.sessions-per-user:32}") int maxSessions) {
        if (maxSessions <= 0) {
            throw new IllegalArgumentException("사용자별 세션 수는 양수여야 합니다.");
        }
        this.redis = redis;
        this.maxSessions = maxSessions;
    }

    public void create(Long userId, String sessionId, Instant expiresAt) {
        save(userId, "", sessionId, expiresAt);
    }

    public boolean rotate(Long userId, String previous, String next, Instant expiresAt) {
        return save(userId, previous, next, expiresAt);
    }

    public boolean isActive(Long userId, String sessionId) {
        Double expiresAt = redis.opsForZSet().score(key(userId), sessionId);
        return expiresAt != null && expiresAt > System.currentTimeMillis();
    }

    public void revoke(Long userId, String sessionId) {
        redis.opsForZSet().remove(key(userId), sessionId);
    }

    public void deleteAllRefreshToken(Long userId) {
        redis.delete(key(userId));
    }

    private boolean save(Long userId, String previous, String next, Instant expiresAt) {
        Long saved = redis.execute(SAVE, List.of(key(userId)), Long.toString(System.currentTimeMillis()),
                previous, next, Long.toString(expiresAt.toEpochMilli()), Integer.toString(maxSessions));
        return Long.valueOf(1).equals(saved);
    }

    private String key(Long userId) {
        return "auth:sessions:" + userId;
    }
}
