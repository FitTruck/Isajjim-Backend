package kr.co.isajjim.infra.ai.photo;

import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.infra.ai.photo.Detection.Size;

import java.util.Map;

import static java.util.Map.entry;
import static kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel.*;

/**
 * 품목별로 있을 수 있는 크기(mm). 긴 수평 변, 짧은 수평 변, 높이의 최소·최대 순서다.
 * 식물이나 이불처럼 상자 모양이 아닌 품목은 범위를 두지 않는다.
 */
final class DimensionBounds {

    private record Range(double min, double max) {
        boolean grosslyExceededBy(double value) {
            return value < 0.5 * min || value > 2 * max;
        }
    }

    private record Bounds(Range longSide, Range shortSide, Range height) {}

    private static final Map<FurnitureLabel, Bounds> BOUNDS = Map.ofEntries(
            // 직선형 소파의 짧은 변은 1,100 이하지만, ㄱ자 소파는 카우치 길이까지 짧은 변에 포함된다.
            bounds(SOFA, 1200, 3200, 700, 3200, 600, 1100),
            bounds(SOFA_BED, 1500, 2200, 800, 1100, 550, 1100),
            bounds(LOVESEAT, 1200, 1800, 700, 1000, 600, 1000),
            bounds(FUTON, 1400, 2100, 700, 1100, 300, 900),
            bounds(CHAISE_LONGUE, 1400, 2000, 600, 900, 600, 1000),
            bounds(ARMCHAIR, 600, 1000, 600, 1000, 700, 1100),
            bounds(CHAIR, 400, 750, 400, 750, 700, 1200),
            bounds(ROCKING_CHAIR, 600, 1100, 500, 700, 700, 1200),
            bounds(RECLINER, 700, 1100, 800, 1100, 700, 1100),
            bounds(FOLDING_CHAIR, 400, 550, 400, 600, 750, 1000),
            bounds(DECK_CHAIR, 900, 1900, 500, 700, 600, 1100),
            bounds(HIGHCHAIR, 400, 600, 400, 600, 800, 1100),
            bounds(STOOL, 300, 600, 300, 600, 350, 800),
            bounds(STEP_STOOL, 300, 550, 300, 500, 250, 600),
            bounds(FOOTSTOOL, 300, 600, 300, 500, 250, 500),
            bounds(OTTOMAN, 400, 1300, 400, 800, 300, 550),
            bounds(BENCH, 900, 2000, 300, 600, 350, 900),
            bounds(BED, 1950, 2150, 1000, 1900, 200, 700),
            bounds(BUNK_BED, 1950, 2150, 1000, 1300, 1400, 2000),
            bounds(CRIB, 1100, 1400, 600, 800, 800, 1100),
            bounds(MATTRESS, 1950, 2100, 1000, 1800, 100, 400),
            bounds(TABLE, 600, 2400, 500, 1200, 350, 800),
            bounds(DINING_TABLE, 900, 2400, 700, 1200, 700, 760),
            bounds(COFFEE_TABLE, 600, 1400, 400, 700, 300, 550),
            bounds(KITCHEN_TABLE, 900, 2000, 700, 1100, 700, 760),
            bounds(DESK, 800, 1800, 450, 800, 690, 760),
            bounds(BOOKCASE, 600, 1200, 250, 450, 800, 2400),
            bounds(CUPBOARD, 500, 1200, 350, 650, 700, 2100),
            bounds(WARDROBE, 600, 3700, 550, 700, 1700, 2300),
            bounds(DRESSER, 700, 1800, 400, 600, 700, 1300),
            bounds(DRAWER, 400, 1200, 400, 600, 300, 1300),
            bounds(FILE_CABINET, 450, 750, 350, 600, 650, 1400),
            bounds(CABINET, 400, 1200, 300, 600, 600, 2000),
            bounds(ARMOIRE, 800, 3700, 500, 700, 1700, 2300),
            bounds(LOCKER, 300, 900, 400, 600, 1500, 2000),
            bounds(SHELF, 400, 1200, 250, 600, 300, 2400),
            bounds(PIANO, 1300, 1600, 500, 800, 1000, 1400),
            bounds(HEADBOARD, 1200, 2200, 40, 200, 400, 1300),
            bounds(REFRIGERATOR, 550, 1000, 550, 850, 1000, 2000),
            bounds(MICROWAVE_OVEN, 440, 600, 300, 500, 250, 400),
            bounds(OVEN, 550, 750, 550, 700, 550, 950),
            bounds(STOVE, 500, 900, 500, 700, 450, 950),
            bounds(DISHWASHER, 550, 650, 550, 650, 800, 900),
            bounds(AUTOMATIC_WASHER, 550, 830, 550, 700, 800, 1000),
            bounds(WASHER_DRYER, 550, 880, 550, 720, 800, 1900),
            bounds(WATER_HEATER, 400, 650, 400, 650, 900, 1800),
            bounds(AIR_CONDITIONER, 500, 1100, 150, 450, 250, 1900),
            bounds(HEATER, 300, 800, 150, 400, 300, 800),
            bounds(FAN, 250, 600, 250, 600, 250, 1400),
            bounds(VACUUM_CLEANER, 250, 500, 250, 450, 250, 1200),
            bounds(SEWING_MACHINE, 350, 600, 200, 350, 250, 400),
            bounds(TOASTER, 250, 400, 150, 250, 180, 300),
            bounds(TOASTER_OVEN, 350, 550, 300, 450, 250, 400),
            bounds(BLENDER, 150, 250, 150, 250, 300, 500),
            bounds(COFFEE_MAKER, 200, 350, 150, 300, 250, 450),
            bounds(FOOD_PROCESSOR, 150, 300, 150, 300, 250, 500),
            bounds(KETTLE, 150, 300, 150, 250, 180, 300),
            bounds(TEAKETTLE, 150, 300, 150, 250, 180, 300),
            bounds(TELEVISION_SET, 700, 1950, 40, 150, 400, 950),
            bounds(COMPUTER_MONITOR, 450, 900, 50, 250, 300, 600),
            bounds(LAPTOP_COMPUTER, 250, 400, 180, 300, 10, 250),
            bounds(PRINTER, 350, 550, 300, 500, 150, 400),
            bounds(SPEAKER_STERO_EQUIPMENT, 150, 600, 150, 350, 100, 700),
            bounds(STEREO_SOUND_SYSTEM, 200, 450, 250, 400, 80, 300),
            bounds(SUBWOOFER, 250, 450, 250, 450, 250, 500),
            bounds(LAMP, 100, 600, 100, 600, 200, 1000),
            bounds(TABLE_LAMP, 100, 450, 100, 450, 250, 700),
            bounds(CHANDELIER, 300, 1000, 300, 1000, 300, 900),
            bounds(LANTERN, 100, 400, 100, 400, 150, 600),
            bounds(MIRROR, 200, 1200, 10, 60, 300, 2000),
            bounds(PAINTING, 300, 2000, 10, 60, 300, 1500),
            bounds(POSTER, 300, 1500, 2, 30, 400, 1500),
            bounds(CLOCK, 150, 500, 20, 120, 150, 500),
            bounds(WALL_CLOCK, 200, 600, 20, 80, 200, 600),
            bounds(VASE, 80, 350, 80, 350, 150, 600),
            bounds(FLOWERPOT, 120, 500, 120, 500, 120, 500),
            bounds(PILLOW, 300, 800, 300, 700, 100, 300),
            bounds(CUSHION, 300, 700, 300, 700, 100, 350),
            bounds(CURTAIN, 800, 4000, 10, 120, 900, 2800),
            bounds(BATHTUB, 1400, 1800, 700, 800, 400, 650),
            bounds(TOILET, 600, 750, 350, 500, 700, 1000),
            bounds(SINK, 400, 700, 350, 550, 150, 250),
            bounds(KITCHEN_SINK, 500, 1000, 400, 600, 150, 300),
            bounds(WASHBASIN, 400, 700, 350, 550, 150, 250),
            bounds(FIREPLACE, 700, 1600, 300, 600, 700, 1400)
    );

    private DimensionBounds() {}

    /** 범위를 조금 벗어난 값은 유지하고, 절반 미만이거나 두 배를 넘는 값만 측정 실패로 본다. */
    static boolean isImplausible(FurnitureLabel label, Size size) {
        Bounds bounds = BOUNDS.get(label);
        return bounds != null
                && (bounds.longSide().grosslyExceededBy(Math.max(size.width(), size.depth()))
                || bounds.shortSide().grosslyExceededBy(Math.min(size.width(), size.depth()))
                || bounds.height().grosslyExceededBy(size.height()));
    }

    private static Map.Entry<FurnitureLabel, Bounds> bounds(
            FurnitureLabel label, double longMin, double longMax, double shortMin, double shortMax,
            double heightMin, double heightMax) {
        return entry(label, new Bounds(
                new Range(longMin, longMax), new Range(shortMin, shortMax), new Range(heightMin, heightMax)));
    }
}
