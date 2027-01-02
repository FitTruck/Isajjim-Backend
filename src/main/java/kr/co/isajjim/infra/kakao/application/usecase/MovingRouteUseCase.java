package kr.co.isajjim.infra.kakao.application.usecase;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.kakao.application.request.MovingRouteRequest;
import kr.co.isajjim.infra.kakao.application.response.MovingRouteResponse;
import kr.co.isajjim.infra.kakao.domain.service.KakaoRouteClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MovingRouteUseCase {

    private static final int MAX_POINTS = 1500;
    private final KakaoRouteClient client;

    public MovingRouteResponse getMovingRoute(MovingRouteRequest request) {
        var from = client.geocode(request.origin());
        var to = client.geocode(request.destination());
        if (from.equals(to)) throw new BaseException(ResponseCode.NOT_FOUND);
        var route = client.directions(from, to);
        List<double[]> points = new ArrayList<>();
        for (var section : route.sections()) {
            if (section == null || section.roads() == null || section.roads().isEmpty()) throw unavailable();
            for (var road : section.roads()) {
                if (road == null) throw unavailable();
                addRoad(points, road.vertexes());
            }
        }
        if (points.size() < 2) throw unavailable();
        return new MovingRouteResponse(route.summary().distance(), route.summary().duration(), simplify(points));
    }

    private void addRoad(List<double[]> points, double[] vertices) {
        if (vertices == null || vertices.length < 4 || vertices.length % 2 != 0) throw unavailable();
        for (int i = 0; i < vertices.length; i += 2) {
            double x = vertices[i], y = vertices[i + 1];
            if (!KakaoRouteClient.isKoreanCoordinate(x, y)) throw unavailable();
            if (!points.isEmpty()) {
                double[] last = points.get(points.size() - 1);
                if (last[0] == x && last[1] == y) continue;
            }
            points.add(new double[]{x, y});
        }
    }

    // 출발·도착 좌표를 고정하고 장거리 경로에서만 서로 가까운 점을 줄인다.
    private List<double[]> simplify(List<double[]> points) {
        if (points.size() <= MAX_POINTS) return points;
        List<double[]> reduced = new ArrayList<>();
        for (double step = 0.0001; ; step *= 2) {
            reduced.clear();
            double[] last = points.get(0);
            reduced.add(last);
            for (int i = 1; i < points.size() - 1; i++) {
                double[] next = points.get(i);
                if (Math.hypot(next[0] - last[0], next[1] - last[1]) >= step) {
                    reduced.add(next);
                    last = next;
                }
            }
            reduced.add(points.get(points.size() - 1));
            if (reduced.size() <= MAX_POINTS) return reduced;
        }
    }

    private static BaseException unavailable() {
        return new BaseException(ResponseCode.SERVICE_UNAVAILABLE);
    }
}
