package kr.co.isajjim.domains.furniture.persistence;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import kr.co.isajjim.domains.furniture.domain.FurnitureEvidence;
import tools.jackson.databind.json.JsonMapper;

/** Bounded, immutable snapshot of up to one observation per input photo. */
@Converter
public class FurnitureEvidenceConverter implements AttributeConverter<FurnitureEvidence, String> {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Override
    public String convertToDatabaseColumn(FurnitureEvidence value) {
        return value == null ? null : JSON.writeValueAsString(value);
    }

    @Override
    public FurnitureEvidence convertToEntityAttribute(String value) {
        return value == null ? null : JSON.readValue(value, FurnitureEvidence.class);
    }
}
