package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

/** 한 사진에서 서랍장과 그 서랍 칸을 따로 센 경우 서랍 칸을 뺀다. */
final class PartFilter {

    private PartFilter() {}

    static List<Detection> withoutDrawerFaces(List<Detection> detections) {
        Set<Integer> faces = new HashSet<>();
        for (Detection detection : detections) {
            if (detection.label() == FurnitureLabel.DRESSER) {
                faces.addAll(drawerFaces(detection.box(), detections));
            }
        }
        return IntStream.range(0, detections.size())
                .filter(index -> !faces.contains(index))
                .mapToObj(detections::get)
                .toList();
    }

    private static List<Integer> drawerFaces(BoundingBox dresser, List<Detection> detections) {
        List<Integer> inside = new ArrayList<>();
        for (int i = 0; i < detections.size(); i++) {
            BoundingBox box = detections.get(i).box();
            double overlap = dresser.overlap(box);
            if (detections.get(i).label() == FurnitureLabel.DRAWER && overlap > 0 && overlap >= 0.95 * box.area()
                    && dresser.overlapHeight(box) <= 0.6 * dresser.height()) {
                inside.add(i);
            }
        }
        // 거의 전체 폭인 칸이 위아래로 쌓여 있어야 서랍장의 일부로 본다. 바닥에 놓인 별도 서랍은 유지한다.
        for (int i = 0; i < inside.size(); i++) {
            for (int j = i + 1; j < inside.size(); j++) {
                BoundingBox a = detections.get(inside.get(i)).box();
                BoundingBox b = detections.get(inside.get(j)).box();
                if (a.overlapWidth(b) >= 0.6 * dresser.width()
                        && a.overlapHeight(b) <= 0.1 * Math.min(a.height(), b.height())) {
                    return inside;
                }
            }
        }
        return List.of();
    }
}
