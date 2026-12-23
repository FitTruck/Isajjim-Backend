package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.global.llm.UnusableAnswerException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 모델이 답한 JSON을 검증하고 원본 사진의 픽셀 좌표와 mm로 바꾼다. */
final class RoomAnswer {

    private static final int MAX_ITEMS = 500;
    private static final Set<String> FIELDS =
            Set.of("label", "box_2d", "confidence", "width_cm", "depth_cm", "height_cm");
    private static final JsonMapper JSON = JsonMapper.builder(
                    JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    /** cm 단위 크기. 모르는 변은 null이다. */
    private record Item(FurnitureLabel label, List<Integer> box, double confidence,
                        Double width, Double depth, Double height) {
        Item withConfidence(double value) {
            return new Item(label, box, value, width, depth, height);
        }
    }

    private record Place(FurnitureLabel label, List<Integer> box) {}

    private RoomAnswer() {}

    static List<Detection> parse(String answer, Photo.PixelSize size) {
        JsonNode root;
        try {
            root = JSON.readTree(answer);
        } catch (JacksonException e) {
            // 원인 예외에는 모델 응답 일부가 들어 있으므로 연결하지 않는다.
            throw new UnusableAnswerException("JSON이 아닌 답변");
        }
        JsonNode objects = root.path("objects");
        require(root.isObject() && root.size() == 1 && objects.isArray() && objects.size() <= MAX_ITEMS, "목록 형식 오류");

        Map<Place, Item> items = new LinkedHashMap<>();
        for (JsonNode node : objects) {
            Item item = item(node);
            items.merge(new Place(item.label(), item.box()), item, RoomAnswer::moreConfident);
        }
        return PartFilter.withoutDrawerFaces(items.values().stream().map(item -> detection(item, size)).toList());
    }

    private static Item moreConfident(Item one, Item other) {
        require(one.equals(other.withConfidence(one.confidence())), "같은 위치의 물건 정보 불일치");
        return other.confidence() > one.confidence() ? other : one;
    }

    private static Item item(JsonNode node) {
        require(node.isObject() && Set.copyOf(node.propertyNames()).equals(FIELDS), "물건 필드 오류");
        return new Item(label(node.get("label")), box(node.get("box_2d")), number(node.get("confidence"), 0, 1),
                length(node.get("width_cm")), length(node.get("depth_cm")), length(node.get("height_cm")));
    }

    private static FurnitureLabel label(JsonNode node) {
        require(node.isString(), "품목 형식 오류");
        FurnitureLabel label;
        try {
            label = FurnitureLabel.from(node.stringValue());
        } catch (IllegalArgumentException e) {
            throw new UnusableAnswerException("지원하지 않는 품목");
        }
        // 의류는 부피를 크기로 나타낼 수 없어 이 질문에서 다루지 않는다.
        require(label != FurnitureLabel.CLOTHING, "지원하지 않는 품목");
        return label == FurnitureLabel.TV ? FurnitureLabel.TELEVISION_SET : label;
    }

    private static List<Integer> box(JsonNode node) {
        require(node.isArray() && node.size() == 4, "좌표 형식 오류");
        List<Integer> box = new ArrayList<>();
        for (JsonNode value : node) {
            require(value.isInt() && value.intValue() >= 0 && value.intValue() <= 1000, "좌표 범위 오류");
            box.add(value.intValue());
        }
        return List.copyOf(box);
    }

    private static Double length(JsonNode node) {
        return node.isNull() ? null : number(node, 0.1, 1000);
    }

    private static double number(JsonNode node, double min, double max) {
        require(node.isNumber() && node.doubleValue() >= min && node.doubleValue() <= max, "숫자 범위 오류");
        return node.doubleValue();
    }

    private static Detection detection(Item item, Photo.PixelSize size) {
        BoundingBox box = new BoundingBox(
                item.box().get(1) * size.width() / 1000d, item.box().get(0) * size.height() / 1000d,
                item.box().get(3) * size.width() / 1000d, item.box().get(2) * size.height() / 1000d);
        require(round(box.left(), 2) < round(box.right(), 2) && round(box.top(), 2) < round(box.bottom(), 2),
                "넓이가 없는 좌표");
        return new Detection(item.label(), item.confidence(), box, size(item));
    }

    private static Detection.Size size(Item item) {
        if (item.width() == null || item.depth() == null || item.height() == null) {
            return null;
        }
        Detection.Size size = new Detection.Size(
                round(item.width() * 10, 1), round(item.depth() * 10, 1), round(item.height() * 10, 1));
        return DimensionBounds.isImplausible(item.label(), size) ? null : size;
    }

    static double round(double value, int digits) {
        return new BigDecimal(value).setScale(digits, RoundingMode.HALF_EVEN).doubleValue();
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new UnusableAnswerException(message);
        }
    }
}
