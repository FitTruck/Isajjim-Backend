package kr.co.isajjim.global.health;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class HealthControllerTest {

    private final ApplicationAvailability availability = mock(ApplicationAvailability.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final HealthController health = new HealthController(availability, jdbc, redis);

    @DisplayName("서버가 시작 중이거나 종료 중이면 준비 상태 확인에 실패해 트래픽을 받지 않는다.")
    @Test
    void startupAndShutdownDoNotAcceptTraffic() {
        when(availability.getReadinessState()).thenReturn(ReadinessState.REFUSING_TRAFFIC);
        assertThat(health.ready().getStatusCode().value()).isEqualTo(503);
        verifyNoInteractions(jdbc, redis);
    }

    @DisplayName("DB나 Redis에 연결할 수 없어도 준비 상태 응답에 연결 정보를 노출하지 않는다.")
    @Test
    void storageFailuresDoNotExposeConnectionDetails() {
        when(availability.getReadinessState()).thenReturn(ReadinessState.ACCEPTING_TRAFFIC);
        when(jdbc.queryForObject("select 1", Integer.class)).thenReturn(1)
                .thenThrow(new DataAccessResourceFailureException("test"));
        var noRedis = health.ready();
        assertThat(noRedis.getStatusCode().value()).isEqualTo(503);
        assertThat(noRedis.hasBody()).isFalse();
        var noDatabase = health.ready();
        assertThat(noDatabase.getStatusCode().value()).isEqualTo(503);
        assertThat(noDatabase.hasBody()).isFalse();
    }
}
