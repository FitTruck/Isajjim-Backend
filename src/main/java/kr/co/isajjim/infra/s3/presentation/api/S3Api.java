package kr.co.isajjim.infra.s3.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.global.annotation.swagger.ApiErrorResponseExplanation;
import kr.co.isajjim.global.annotation.swagger.ApiResponseExplanations;
import kr.co.isajjim.global.annotation.swagger.ApiSuccessResponseExplanation;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.infra.s3.application.dto.PresignedUrlListResponse;
import kr.co.isajjim.infra.s3.application.dto.PresignedUrlRequest;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Image", description = "Presigned Url API")
public interface S3Api {

    @Operation(
            summary = "Presigned Url 발급",
            description = "발급된 presignedUrl에 사진을 PUT으로 업로드합니다. fileUrl은 요청한 사용자와 폴더에서만 사용할 수 있습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PresignedUrlListResponse.class,
                    description = "발급 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_FILE_NAME),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.UNSUPPORTED_FILE_TYPE),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.TOO_MANY_REQUESTS)
            }
    )
    ResponseEntity<ApiResponse<PresignedUrlListResponse>> getPresignedUrl(
            @RequestBody @Valid PresignedUrlRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );
}
