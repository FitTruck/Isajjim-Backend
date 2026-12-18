package kr.co.isajjim.domains.user.application.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileImageRequest(
        @NotBlank @Size(max = 255)
        String fileUrl
) {
}
