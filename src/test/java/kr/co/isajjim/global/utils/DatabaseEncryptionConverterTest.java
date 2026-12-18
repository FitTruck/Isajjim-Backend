package kr.co.isajjim.global.utils;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseEncryptionConverterTest {

    private final DatabaseEncryptionConverter converter =
            new DatabaseEncryptionConverter(Base64.getEncoder().encodeToString(new byte[16]));

    @DisplayName("기존 형식의 암호문을 복호화할 수 있고, 암호화할 때마다 새 nonce를 사용한다.")
    @Test
    void readsLegacyCiphertextAndGeneratesFreshNonces() {
        // be80050의 변환기로 16바이트 영(零) 키와 테스트 문자열을 암호화한 결과다.
        String legacy = "J+gp90jCPaJZBOTVmR9PjIZ27Ihyw1yxi+MwjgWUuyTgrPZILt2PryY9mJpg4WIdDk4oEW+SKmYH2A==";
        assertThat(converter.convertToEntityAttribute(legacy)).isEqualTo("테스트-legacy-refresh-token");
        String token = "refresh-테스트-".repeat(60);
        String stored = converter.convertToDatabaseColumn(token);
        assertThat(stored).isNotEqualTo(converter.convertToDatabaseColumn(token));
        assertThat(converter.convertToEntityAttribute(stored)).isEqualTo(token);
        assertThat(converter.convertToDatabaseColumn(" ")).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
    }

    @DisplayName("잘못된 키, 잘린 암호문, 인증에 실패한 암호문은 복호화하지 않는다.")
    @Test
    void rejectsInvalidKeysTruncationAndAuthenticationFailures() {
        assertThatThrownBy(() -> new DatabaseEncryptionConverter("c2hvcnQ="))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> converter.convertToEntityAttribute("AQID"))
                .isInstanceOf(IllegalStateException.class);
        byte[] tampered = Base64.getDecoder().decode(converter.convertToDatabaseColumn("test-data"));
        tampered[tampered.length - 1] ^= 1;
        assertThatThrownBy(() -> converter.convertToEntityAttribute(Base64.getEncoder().encodeToString(tampered)))
                .isInstanceOf(IllegalStateException.class);
    }
}
