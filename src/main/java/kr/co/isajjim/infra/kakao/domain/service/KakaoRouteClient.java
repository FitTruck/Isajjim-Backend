package kr.co.isajjim.infra.kakao.domain.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

@Service
public class KakaoRouteClient {

    private static final String ADDRESS = "https://dapi.kakao.com/v2/local/search/address.json?size=1&query={query}";
    private static final String DIRECTIONS = "https://apis-navi.kakaomobility.com/v1/directions"
            + "?origin={x1},{y1}&destination={x2},{y2}&priority=RECOMMEND&summary=false&alternatives=false";

    private final RestClient client;
    private final String key;

    @Autowired
    public KakaoRouteClient(@Value("${KAKAO_MOBILITY_REST_API_KEY:}") String key) {
        this(createClient(), key);
    }

    KakaoRouteClient(RestClient client, String key) {
        this.client = client;
        this.key = key.strip();
    }

    private static RestClient createClient() {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(factory).build();
    }

    public Coordinate geocode(String address) {
        var result = get(ADDRESS, Addresses.class, address.strip());
        if (result.documents() == null) throw unavailable();
        if (result.documents().isEmpty()) throw new BaseException(ResponseCode.NOT_FOUND);
        Coordinate point = result.documents().get(0);
        if (point == null || !isKoreanCoordinate(point.x(), point.y())) throw unavailable();
        return point;
    }

    public Route directions(Coordinate from, Coordinate to) {
        var result = get(DIRECTIONS, Directions.class, from.x(), from.y(), to.x(), to.y());
        if (result.routes() == null || result.routes().isEmpty()) throw unavailable();
        Route route = result.routes().get(0);
        if (route == null || route.resultCode() == null) throw unavailable();
        if (route.resultCode() != 0) throw new BaseException(ResponseCode.NOT_FOUND);
        if (route.summary() == null || route.summary().distance() <= 0 || route.summary().duration() <= 0
                || route.sections() == null || route.sections().isEmpty()) throw unavailable();
        return route;
    }

    private <T> T get(String url, Class<T> type, Object... params) {
        if (key.isBlank()) throw unavailable();
        try {
            T result = client.get().uri(url, params).header(HttpHeaders.AUTHORIZATION, "KakaoAK " + key)
                    .retrieve().body(type);
            if (result == null) throw unavailable();
            return result;
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    public static boolean isKoreanCoordinate(double x, double y) {
        return x >= 124 && x <= 132 && y >= 32 && y <= 39;
    }

    private static BaseException unavailable() {
        return new BaseException(ResponseCode.SERVICE_UNAVAILABLE);
    }

    private record Addresses(List<Coordinate> documents) {}
    private record Directions(List<Route> routes) {}
    public record Coordinate(double x, double y) {}
    public record Route(@JsonProperty("result_code") Integer resultCode, Summary summary, List<Section> sections) {}
    public record Summary(int distance, int duration) {}
    public record Section(List<Road> roads) {}
    public record Road(double[] vertexes) {}
}
