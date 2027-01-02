package kr.co.isajjim.infra.kakao.domain.service;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.kakao.application.request.MovingRouteRequest;
import kr.co.isajjim.infra.kakao.application.usecase.MovingRouteUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class KakaoRouteClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final MovingRouteUseCase routes = new MovingRouteUseCase(new KakaoRouteClient(builder.build(), "test"));
    private final MovingRouteRequest request = new MovingRouteRequest("서울 중구 세종대로 110", "부산 연제구 중앙대로 1001");

    private void addresses() {
        server.expect(header("Authorization", "KakaoAK test"))
                .andExpect(r -> assertThat(r.getURI().getQuery()).contains("query=" + request.origin()))
                .andRespond(withSuccess("{\"documents\":[{\"x\":\"127.0\",\"y\":\"37.0\"}]}", MediaType.APPLICATION_JSON));
        server.expect(header("Authorization", "KakaoAK test"))
                .andRespond(withSuccess("{\"documents\":[{\"x\":\"129.0\",\"y\":\"35.0\"}]}", MediaType.APPLICATION_JSON));
    }

    @DisplayName("장거리 경로를 줄여도 출발지와 도착지, 카카오가 응답한 거리와 시간은 유지한다.")
    @Test
    void simplifiesLongRoutesWithoutChangingSummary() {
        addresses();
        String vertices = IntStream.rangeClosed(0, 2000)
                .mapToObj(i -> (127 + i * 0.001) + "," + (37 - i * 0.001))
                .collect(Collectors.joining(","));
        server.expect(requestTo("https://apis-navi.kakaomobility.com/v1/directions?origin=127.0,37.0"
                        + "&destination=129.0,35.0&priority=RECOMMEND&summary=false&alternatives=false"))
                .andExpect(header("Authorization", "KakaoAK test"))
                .andRespond(withSuccess("""
                        {"routes":[{"result_code":0,"summary":{"distance":396638,"duration":16669},
                        "sections":[{"roads":[{"name":"경부고속도로","vertexes":[%s]}]}]}]}
                        """.formatted(vertices), MediaType.APPLICATION_JSON));

        var result = routes.getMovingRoute(request);

        assertThat(result.distance()).isEqualTo(396638);
        assertThat(result.duration()).isEqualTo(16669);
        assertThat(result.points().size()).isBetween(2, 1500);
        assertThat(result.points().get(0)).containsExactly(127, 37);
        assertThat(result.points().get(result.points().size() - 1)).containsExactly(129, 35);
        server.verify();
    }

    @DisplayName("주소가 없으면 추가 API를 호출하지 않는다.")
    @Test
    void unknownAddress() {
        server.expect(anything()).andRespond(withSuccess("{\"documents\":[]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> routes.getMovingRoute(request)).isInstanceOfSatisfying(BaseException.class,
                e -> assertThat(e.getResponseCode()).isEqualTo(ResponseCode.NOT_FOUND));
        server.verify();
    }

    @DisplayName("외부 오류 응답과 주소를 클라이언트에 전달하지 않는다.")
    @Test
    void unavailable() {
        addresses();
        server.expect(anything()).andRespond(withServerError().body("internal failure"));
        assertThatThrownBy(() -> routes.getMovingRoute(request)).isInstanceOfSatisfying(BaseException.class,
                e -> assertThat(e.getResponseCode()).isEqualTo(ResponseCode.SERVICE_UNAVAILABLE))
                .hasNoCause();
        server.verify();
    }

    @DisplayName("경로를 찾을 수 없는 섬 구간에 임의의 주행 선을 반환하지 않는다.")
    @Test
    void noRoute() {
        addresses();
        server.expect(anything()).andRespond(withSuccess("{\"routes\":[{\"result_code\":104}]}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> routes.getMovingRoute(request)).isInstanceOfSatisfying(BaseException.class,
                e -> assertThat(e.getResponseCode()).isEqualTo(ResponseCode.NOT_FOUND));
        server.verify();
    }
}
