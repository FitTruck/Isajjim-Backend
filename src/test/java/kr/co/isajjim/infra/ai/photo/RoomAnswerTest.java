package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.global.llm.UnusableAnswerException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;

class RoomAnswerTest {

    private static final Photo.PixelSize SIZE = new Photo.PixelSize(2000, 1000);
    private static final String SOFA = """
            {"label":"sofa","box_2d":[100,200,500,600],"confidence":0.9,"width_cm":180.04,"depth_cm":90,"height_cm":85}""";

    @DisplayName("0~1,000 좌표는 사진의 픽셀로, cm는 mm로 바꾼다.")
    @Test
    void convertsCoordinatesAndUnits() {
        assertThat(parse(SOFA)).singleElement().satisfies(item -> {
            assertThat(item.label()).isEqualTo(FurnitureLabel.SOFA);
            assertThat(item.box()).isEqualTo(new BoundingBox(400, 100, 1200, 500));
            assertThat(item.size()).isEqualTo(new Detection.Size(1800.4, 900, 850));
        });
    }

    @DisplayName("빈 목록은 옮길 물건이 없는 방이다.")
    @Test
    void acceptsEmptyRoom() {
        assertThat(parse()).isEmpty();
    }

    @DisplayName("한 변을 모르거나 품목의 일반적인 크기를 크게 벗어나면 물건은 남기고 크기만 비운다.")
    @ParameterizedTest
    @ValueSource(strings = {"\"width_cm\":null", "\"width_cm\":900", "\"width_cm\":20"})
    void keepsItemsWithoutTrustworthySize(String width) {
        assertThat(parse(SOFA.replace("\"width_cm\":180.04", width))).singleElement()
                .satisfies(item -> assertThat(item.measured()).isFalse());
    }

    @DisplayName("스탠드 조명이나 소형 냉장고처럼 흔한 크기는 버리지 않는다.")
    @ParameterizedTest
    @CsvSource({"lamp,35,35,160", "air_conditioner,30,30,180", "speaker_(stero_equipment),95,9,6",
            "refrigerator,50,50,60", "piano,150,160,100", "mattress,200,100,5"})
    void keepsOrdinarySizes(String label, int width, int depth, int height) {
        assertThat(parse(sized(label, width, depth, height))).singleElement()
                .extracting(Detection::size).isEqualTo(new Detection.Size(width * 10, depth * 10, height * 10));
    }

    @DisplayName("같은 품목이라도 있을 수 없는 크기는 버린다.")
    @ParameterizedTest
    @CsvSource({"lamp,35,35,250", "air_conditioner,15,15,180", "speaker_(stero_equipment),200,9,6",
            "speaker_(stero_equipment),95,9,2", "refrigerator,50,50,30", "piano,250,250,100", "mattress,200,100,2"})
    void dropsAbsurdSizes(String label, int width, int depth, int height) {
        assertThat(parse(sized(label, width, depth, height))).singleElement()
                .satisfies(item -> assertThat(item.measured()).isFalse());
    }

    @DisplayName("같은 물건을 두 번 답하면 확신도가 높은 것 하나만 쓴다.")
    @Test
    void mergesRepeatedItems() {
        assertThat(parse(SOFA, SOFA.replace("0.9", "0.95"))).singleElement()
                .extracting(Detection::confidence).isEqualTo(0.95);
    }

    @DisplayName("TV의 두 이름은 같은 품목으로 본다.")
    @Test
    void mergesTelevisionNames() {
        assertThat(parse(SOFA.replace("sofa", "tv"), SOFA.replace("sofa", "television_set"))).singleElement()
                .extracting(Detection::label).isEqualTo(FurnitureLabel.TELEVISION_SET);
    }

    @DisplayName("서랍장 안에 쌓인 서랍 칸은 빼고, 바닥에 따로 놓인 서랍은 센다.")
    @Test
    void dropsDrawerFacesInsideDresser() {
        String dresser = item("dresser", "[100,100,700,500]");
        String upper = item("drawer", "[120,110,280,490]");
        String lower = item("drawer", "[300,110,460,490]");
        String separate = item("drawer", "[500,600,700,900]");

        assertThat(parse(dresser, upper, lower, separate)).extracting(Detection::label)
                .containsExactly(FurnitureLabel.DRESSER, FurnitureLabel.DRAWER);
        // 한 칸만으로는 서랍장의 일부라고 단정하지 않는다.
        assertThat(parse(dresser, upper)).hasSize(2);
    }

    @DisplayName("약속한 형식이 아니거나 값이 범위를 벗어난 답변은 쓰지 않고, 오류에 답변 내용을 남기지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {
            "secret", "[]", "{}", "{\"objects\":null}", "{\"objects\":[],\"extra\":1}", "{\"objects\":[],\"objects\":[]}",
            "{\"objects\":[]} secret", "{\"objects\":[{\"label\":\"secret\"}]}"})
    void rejectsMalformedAnswers(String answer) {
        assertRejected(answer);
    }

    @DisplayName("물건 하나라도 잘못되면 답변 전체를 쓰지 않는다.")
    @Test
    void rejectsInvalidItems() {
        for (String[] change : new String[][]{
                {"\"sofa\"", "\"spaceship\""}, {"\"sofa\"", "\"clothing\""}, {"\"sofa\"", "3"},
                {"[100,200,500,600]", "[100,200,500]"}, {"[100,200,500,600]", "[100,200,500,1001]"},
                {"[100,200,500,600]", "[100,200.5,500,600]"}, {"[100,200,500,600]", "[500,200,100,600]"},
                {"0.9", "1.1"}, {"0.9", "\"0.9\""}, {"180.04", "0"}, {"180.04", "1001"}, {"180.04", "true"},
                {",\"height_cm\":85", ""}, {"\"height_cm\":85", "\"height_cm\":85,\"note\":\"secret\""}}) {
            assertRejected(answer(SOFA.replace(change[0], change[1])));
        }
        assertRejected(answer(SOFA, SOFA.replace("180.04", "200")));
    }

    @DisplayName("모델에 알려 준 품목은 모두 저장할 수 있는 품목이다.")
    @Test
    void everyLabelInSchemaIsSupported() throws IOException {
        JsonNode schema = JsonMapper.shared().readTree(new ClassPathResource("gemini/room-schema.json").getInputStream());
        JsonNode labels = schema.at("/$defs/_Detection/properties/label/enum");
        Set<FurnitureLabel> supported = EnumSet.noneOf(FurnitureLabel.class);
        for (JsonNode label : labels) {
            supported.add(parse(item(label.stringValue(), "[1,1,9,9]")).get(0).label());
        }
        assertThat(supported).hasSize(labels.size());
        // TV는 TELEVISION_SET으로만 답하게 하고, 옷과 전화기는 묻지 않는다.
        assertThat(EnumSet.complementOf(EnumSet.copyOf(supported))).containsExactlyInAnyOrder(FurnitureLabel.TV,
                FurnitureLabel.CLOTHING, FurnitureLabel.TELEPHONE, FurnitureLabel.CELLULAR_TELEPHONE);
    }

    private static void assertRejected(String answer) {
        assertThatThrownBy(() -> RoomAnswer.parse(answer, SIZE)).isInstanceOf(UnusableAnswerException.class)
                .hasNoCause().hasMessageNotContaining("secret");
    }

    private static List<Detection> parse(String... items) {
        return RoomAnswer.parse(answer(items), SIZE);
    }

    private static String answer(String... items) {
        return "{\"objects\":[" + String.join(",", items) + "]}";
    }

    private static String sized(String label, int width, int depth, int height) {
        return """
                {"label":"%s","box_2d":[1,1,9,9],"confidence":0.8,"width_cm":%d,"depth_cm":%d,"height_cm":%d}"""
                .formatted(label, width, depth, height);
    }

    private static String item(String label, String box) {
        return """
                {"label":"%s","box_2d":%s,"confidence":0.8,"width_cm":null,"depth_cm":null,"height_cm":null}"""
                .formatted(label, box);
    }
}
