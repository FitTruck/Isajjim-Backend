package kr.co.isajjim.global.security.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class SignUpRequestTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @DisplayName("약관 동의 여부를 생략하거나 null로 보내면 동의하지 않은 것으로 처리한다.")
    @Test
    void missingOrNullTermsAgreedMeansNotAgreed() {
        assertThat(read("{\"idToken\":\"token\"}").termsAgreed()).isFalse();
        assertThat(read("{\"idToken\":\"token\",\"termsAgreed\":null}").termsAgreed()).isFalse();
        assertThat(read("{\"idToken\":\"token\",\"termsAgreed\":true}").termsAgreed()).isTrue();
    }

    private SignUpRequest.Oidc read(String json) {
        return mapper.readValue(json, SignUpRequest.Oidc.class);
    }
}
