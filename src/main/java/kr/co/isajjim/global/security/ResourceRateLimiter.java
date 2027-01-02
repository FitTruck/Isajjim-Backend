package kr.co.isajjim.global.security;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ResourceRateLimiter {

    // 첫 요청부터 60초 동안 사용자별로 집계한다. 거부된 요청은 TTL을 늘리지 않는다.
    private static final DefaultRedisScript<Long> ACQUIRE = new DefaultRedisScript<>("""
            local used = tonumber(redis.call('GET', KEYS[1]) or '0')
            if used + tonumber(ARGV[1]) > tonumber(ARGV[2]) then return 0 end
            redis.call('INCRBY', KEYS[1], ARGV[1])
            if used == 0 then redis.call('EXPIRE', KEYS[1], 60) end
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final int analysisImages;
    private final int uploads;
    private final int summaries;
    private final int movingRoutes;

    public ResourceRateLimiter(StringRedisTemplate redis,
                               @Value("${limits.analysis-images-per-minute:100}") int analysisImages,
                               @Value("${limits.uploads-per-minute:200}") int uploads,
                               @Value("${limits.summaries-per-minute:10}") int summaries,
                               @Value("${limits.moving-routes-per-minute:6}") int movingRoutes) {
        this.redis = redis;
        this.analysisImages = analysisImages;
        this.uploads = uploads;
        this.summaries = summaries;
        this.movingRoutes = movingRoutes;
    }

    public void analyze(Long userId, int images) {
        acquire("analysis", userId, images, analysisImages);
    }

    public void upload(Long userId, int count) {
        acquire("upload", userId, count, uploads);
    }

    public void summarize(Long userId) {
        acquire("summary", userId, 1, summaries);
    }

    public void movingRoute(Long userId) {
        acquire("moving-route", userId, 1, movingRoutes);
    }

    private void acquire(String resource, Long userId, int cost, int limit) {
        Long allowed = redis.execute(ACQUIRE, List.of("quota:" + resource + ":" + userId),
                Integer.toString(cost), Integer.toString(limit));
        if (!Long.valueOf(1).equals(allowed)) {
            throw new BaseException(ResponseCode.TOO_MANY_REQUESTS);
        }
    }
}
