package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.infra.ai.photo.ViewMatcher.Match;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/** 한 견적의 서로 다른 사진에 나온 같은 물건을 하나의 실물로 묶는다. */
final class ViewLinker {

    /** 서로 다른 사진 한 장. photo는 견적에서 이 장면이 처음 나온 사진의 순번이다. */
    record View(int photo, List<Detection> detections, ViewFeatures features) {}

    /** 실물의 키. 이 물건이 처음 보인 사진과 그 안에서의 순번이다. */
    record ItemKey(int photo, int index) {}

    record LinkedItem(Detection detection, ItemKey key, boolean original) {}

    /** 한 물건이 둘로 나뉘어 잡혔을 가능성이 있는 쌍 */
    private record Fragments(int kept, int dropped, Detection merged) {}

    private ViewLinker() {}

    /** 입력 순서대로 사진별 물건을 돌려준다. */
    static List<List<LinkedItem>> link(List<View> views) {
        List<View> whole = joinFragments(views);
        Map<ItemKey, Set<ItemKey>> incoming = incomingMatches(whole);
        Map<ItemKey, Set<ItemKey>> groups = new HashMap<>();
        List<List<LinkedItem>> linked = new ArrayList<>();
        for (View view : whole) {
            List<LinkedItem> items = new ArrayList<>();
            for (int i = 0; i < view.detections().size(); i++) {
                ItemKey key = new ItemKey(view.photo(), i);
                // 묶음에 속한 모든 사진과 직접 일치해야 한다. 이어 붙이기만 하면 한 사진의 서로 다른 물건이 합쳐진다.
                Set<ItemKey> previous = incoming.getOrDefault(key, Set.of());
                List<ItemKey> options = previous.stream()
                        .filter(item -> groups.containsKey(item) && previous.containsAll(groups.get(item)))
                        .toList();
                ItemKey item = options.size() == 1 ? options.get(0) : key;
                groups.computeIfAbsent(item, ignored -> new HashSet<>()).add(key);
                items.add(new LinkedItem(view.detections().get(i), item, item.equals(key)));
            }
            linked.add(List.copyOf(items));
        }
        return List.copyOf(linked);
    }

    private static Map<ItemKey, Set<ItemKey>> incomingMatches(List<View> views) {
        Map<ItemKey, Set<ItemKey>> incoming = new HashMap<>();
        for (int i = 0; i < views.size(); i++) {
            for (int j = i + 1; j < views.size(); j++) {
                View first = views.get(i);
                View second = views.get(j);
                for (Match match : match(first, second)) {
                    incoming.computeIfAbsent(new ItemKey(second.photo(), match.right()), ignored -> new HashSet<>())
                            .add(new ItemKey(first.photo(), match.left()));
                }
            }
        }
        return incoming;
    }

    /** 항상 넓은 사진을 잘린 사진 쪽으로 옮긴다. 반대로 하면 잘린 바깥이 바뀐 장면으로 계산된다. */
    private static List<Match> match(View first, View second) {
        if (first.features().pixelCount() >= second.features().pixelCount()) {
            return ViewMatcher.match(first.detections(), second.detections(), first.features(), second.features());
        }
        return ViewMatcher.match(second.detections(), first.detections(), second.features(), first.features())
                .stream().map(match -> new Match(match.right(), match.left())).toList();
    }

    private static List<View> joinFragments(List<View> views) {
        List<View> joined = new ArrayList<>(views);
        for (int i = 0; i < joined.size(); i++) {
            View crop = joined.get(i);
            List<View> others = new ArrayList<>(joined);
            others.remove(i);
            joined.set(i, new View(crop.photo(), joinFragments(crop, others), crop.features()));
        }
        return joined;
    }

    private static List<Detection> joinFragments(View crop, List<View> others) {
        List<Detection> detections = new ArrayList<>(crop.detections());
        Set<Integer> dropped = new HashSet<>();
        for (Fragments fragments : possibleFragments(crop.detections())) {
            if (others.stream().anyMatch(wide -> confirms(wide, crop, fragments))) {
                // 소파는 측정값이 있는 쪽을 그대로 쓰고, 테이블은 합친 영역만 남긴다. 두 치수를 더하지 않는다.
                if (fragments.merged().label() != FurnitureLabel.SOFA) {
                    detections.set(fragments.kept(), fragments.merged());
                }
                dropped.add(fragments.dropped());
            }
        }
        return IntStream.range(0, detections.size())
                .filter(index -> !dropped.contains(index))
                .mapToObj(detections::get)
                .toList();
    }

    private static boolean confirms(View wide, View crop, Fragments fragments) {
        boolean sofa = fragments.merged().label() == FurnitureLabel.SOFA;
        List<Detection> candidates = wide.detections().stream()
                .filter(item -> item.label() == fragments.merged().label()
                        || sofa && item.label() == FurnitureLabel.ARMCHAIR)
                .toList();
        if (candidates.size() != 1 || !candidates.get(0).measured()
                || wide.features().pixelCount() <= crop.features().pixelCount()) {
            return false;
        }
        Detection whole = candidates.get(0);
        return ViewMatcher.confirmsWhole(whole, fragments.merged(), wide.features(), crop.features())
                && (!sofa || !ViewMatcher.match(List.of(whole), List.of(crop.detections().get(fragments.kept())),
                wide.features(), crop.features()).isEmpty());
    }

    private static List<Fragments> possibleFragments(List<Detection> detections) {
        Map<FurnitureLabel, List<Integer>> groups = new EnumMap<>(FurnitureLabel.class);
        for (int i = 0; i < detections.size(); i++) {
            FurnitureLabel label = detections.get(i).label();
            switch (label) {
                case TABLE, DINING_TABLE, KITCHEN_TABLE, COFFEE_TABLE, SOFA ->
                        groups.computeIfAbsent(label, ignored -> new ArrayList<>()).add(i);
                case ARMCHAIR -> groups.computeIfAbsent(FurnitureLabel.SOFA, ignored -> new ArrayList<>()).add(i);
                default -> { }
            }
        }
        List<Fragments> fragments = new ArrayList<>();
        groups.forEach((label, indices) -> {
            if (indices.size() == 2) {
                boolean swap = detections.get(indices.get(0)).label() == FurnitureLabel.ARMCHAIR;
                int kept = indices.get(swap ? 1 : 0);
                int dropped = indices.get(swap ? 0 : 1);
                if (looksSplit(label, detections.get(kept), detections.get(dropped))) {
                    fragments.add(new Fragments(kept, dropped,
                            merge(label, detections.get(kept), detections.get(dropped))));
                }
            }
        });
        return fragments;
    }

    private static boolean looksSplit(FurnitureLabel label, Detection one, Detection other) {
        BoundingBox a = one.box();
        BoundingBox b = other.box();
        double overlap = a.overlapWidth(b);
        double narrower = Math.min(a.width(), b.width());
        double height = Math.max(a.height(), b.height());
        if (overlap < 0.4 * narrower || overlap > 0.8 * narrower || a.overlapHeight(b) < 0.85 * height) {
            return false;
        }
        // 옆자리의 의자는 별도 가구일 수 있다. 측정된 소파 끝에 같은 높이로 걸친 약한 검출만 조각으로 본다.
        return label != FurnitureLabel.SOFA
                || one.label() == FurnitureLabel.SOFA && other.label() == FurnitureLabel.ARMCHAIR
                && one.measured() && other.confidence() < one.confidence()
                && b.width() <= 0.6 * a.width() && a.overlapHeight(b) >= 0.97 * height;
    }

    private static Detection merge(FurnitureLabel label, Detection one, Detection other) {
        return new Detection(label, Math.min(one.confidence(), other.confidence()),
                one.box().union(other.box()), null);
    }
}
