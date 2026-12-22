package kr.co.isajjim.global.security.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReissueRequest(
    @NotBlank
    @Size(max = 4096)
    String refreshToken
) {
}
