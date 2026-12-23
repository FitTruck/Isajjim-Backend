package kr.co.isajjim.domains.furniture.domain.constant;

import com.fasterxml.jackson.annotation.JsonCreator;
import lombok.Getter;

@Getter
public enum FurnitureLabel {
    SOFA,
    SOFA_BED,
    LOVESEAT,
    FUTON,
    CHAISE_LONGUE,
    ARMCHAIR,
    CHAIR,
    ROCKING_CHAIR,
    RECLINER,
    FOLDING_CHAIR,
    DECK_CHAIR,
    HIGHCHAIR,
    STOOL,
    STEP_STOOL,
    FOOTSTOOL,
    OTTOMAN,
    BENCH,
    BED,
    BUNK_BED,
    CRIB,
    MATTRESS,
    TABLE,
    DINING_TABLE,
    COFFEE_TABLE,
    KITCHEN_TABLE,
    DESK,
    BOOKCASE,
    CUPBOARD,
    WARDROBE,
    DRESSER,
    DRAWER,
    FILE_CABINET,
    CABINET,
    ARMOIRE,
    LOCKER,
    SHELF,
    PIANO,
    HEADBOARD,
    REFRIGERATOR,
    MICROWAVE_OVEN,
    OVEN,
    STOVE,
    DISHWASHER,
    AUTOMATIC_WASHER,
    WASHER_DRYER,
    WATER_HEATER,
    AIR_CONDITIONER,
    HEATER,
    FAN,
    VACUUM_CLEANER,
    SEWING_MACHINE,
    TOASTER,
    TOASTER_OVEN,
    BLENDER,
    COFFEE_MAKER,
    FOOD_PROCESSOR,
    KETTLE,
    TEAKETTLE,
    TELEVISION_SET,
    TV,
    COMPUTER_MONITOR,
    LAPTOP_COMPUTER,
    PRINTER,
    SPEAKER_STERO_EQUIPMENT,
    STEREO_SOUND_SYSTEM,
    SUBWOOFER,
    TELEPHONE,
    CELLULAR_TELEPHONE,
    LAMP,
    TABLE_LAMP,
    CHANDELIER,
    LANTERN,
    MIRROR,
    PAINTING,
    POSTER,
    SCULPTURE,
    FIGURINE,
    CLOCK,
    WALL_CLOCK,
    VASE,
    FLOWERPOT,
    PLANT,
    TREE,
    PILLOW,
    CUSHION,
    BLANKET,
    BEDSPREAD,
    QUILT,
    CURTAIN,
    BATHTUB,
    TOILET,
    SINK,
    KITCHEN_SINK,
    WASHBASIN,
    FIREPLACE,
    CLOTHING;

    /** 새 견적에서 기본적으로 집에 남겨 두는 설비. 실제 운반 여부는 저장된 수량을 따른다. */
    public boolean isFixedFixture() {
        return switch (this) {
            case BATHTUB, TOILET, WASHBASIN, SINK, KITCHEN_SINK, WATER_HEATER, FIREPLACE -> true;
            default -> false;
        };
    }

    /** OWLv2 may use either light label in a cropped view of the same fixture. */
    public FurnitureLabel matchKind() {
        return this == TABLE_LAMP ? LAMP : this;
    }

    @JsonCreator
    public static FurnitureLabel from(String value) {
        String normalized = value.toUpperCase()
                .replace("(", "")
                .replace(")", "")
                .replace(" ", "_");
        return FurnitureLabel.valueOf(normalized);
    }
}
