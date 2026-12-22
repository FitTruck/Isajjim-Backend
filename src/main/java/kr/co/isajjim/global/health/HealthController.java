package kr.co.isajjim.global.health;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Hidden
@RestController
@RequiredArgsConstructor
public class HealthController {

    private final ApplicationAvailability availability;
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;

    // 배포 전환 직전에만 확인한다. 연결 정보나 장애 원인을 외부에 노출하지 않는다.
    @GetMapping("/api/health")
    public ResponseEntity<Void> ready() {
        if (availability.getReadinessState() != ReadinessState.ACCEPTING_TRAFFIC) {
            return ResponseEntity.status(503).build();
        }
        try {
            var database = jdbc.queryForObject("select 1", Integer.class);
            var pong = redis.execute((RedisCallback<String>) connection -> connection.ping());
            if (Integer.valueOf(1).equals(database) && "PONG".equals(pong)) {
                return ResponseEntity.ok().build();
            }
        } catch (DataAccessException ignored) {
            // 재시도와 배포 중단은 배포 스크립트에서 처리한다.
        }
        return ResponseEntity.status(503).build();
    }
}
