package kr.co.isajjim.global.security.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class SignUpRequest {

    @Schema(title = "소셜 회원가입 요청 DTO")
    public record Oidc(

            @Schema(description = "OIDC 토큰") @NotBlank(message = "OIDC 토큰은 필수 입력값입니다.") @Size(max = 8192) String idToken,

            @Schema(description = "약관 동의 여부 (생략 시 false)") Boolean termsAgreed,

            @Schema(description = "인증 코드 (Refresh Token 발급용)", example = "c8f2...") @Size(max = 2048) String authCode) {

        public Oidc {
            termsAgreed = Boolean.TRUE.equals(termsAgreed);
        }
    }
}
