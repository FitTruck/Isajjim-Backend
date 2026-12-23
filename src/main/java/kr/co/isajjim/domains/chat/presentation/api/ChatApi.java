package kr.co.isajjim.domains.chat.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.chat.application.dto.request.ChatReportRequest;
import kr.co.isajjim.domains.chat.application.dto.request.ChatRoomCreateRequest;
import kr.co.isajjim.domains.chat.application.dto.response.ChatMessagePageResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomResponse;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.global.annotation.swagger.ApiErrorResponseExplanation;
import kr.co.isajjim.global.annotation.swagger.ApiResponseExplanations;
import kr.co.isajjim.global.annotation.swagger.ApiSuccessResponseExplanation;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "Chat", description = "채팅 API")
public interface ChatApi {

    @Operation(summary = "채팅방 생성 또는 조회", description = "상대방과의 채팅방을 생성하거나 기존 채팅방을 반환합니다. 업체는 견적을 보낸 고객에게만 새 채팅방을 열 수 있습니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = ChatRoomResponse.class, description = "채팅방 조회 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_USER),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.CHAT_REQUIRES_QUOTE)
            }
    )
    ResponseEntity<ApiResponse<ChatRoomResponse>> createOrGetRoom(
            @RequestBody @Valid ChatRoomCreateRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "채팅방 목록 조회", description = "내 채팅방 목록을 최근 메시지 순으로 반환합니다. 업체 앱은 role=PARTNER로 업체로 참여한 방만 조회합니다.")
    @ApiResponseExplanations(success = @ApiSuccessResponseExplanation(responseClass = ChatRoomResponse.class, description = "목록 조회 성공"))
    ResponseEntity<ApiResponse<List<ChatRoomResponse>>> getChatRooms(
            @Parameter(description = "내 역할. 비우면 모든 방을 조회합니다.") @RequestParam(required = false) ChatRole role,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "채팅방 조회", description = "채팅방 하나를 조회합니다. 푸시를 눌러 바로 들어올 때 상대와 견적을 표시하는 데 씁니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = ChatRoomResponse.class, description = "채팅방 조회 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_CHAT_ROOM)
            }
    )
    ResponseEntity<ApiResponse<ChatRoomResponse>> getChatRoom(
            @PathVariable Long roomId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "이전 메시지 조회", description = "채팅방의 이전 메시지를 페이지네이션으로 조회합니다.")
    @ApiResponseExplanations(success = @ApiSuccessResponseExplanation(responseClass = ChatMessagePageResponse.class, description = "메시지 조회 성공"))
    ResponseEntity<ApiResponse<ChatMessagePageResponse>> getMessages(
            @PathVariable Long roomId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "상대 차단", description = "차단하면 서로 메시지를 보낼 수 없고, 이후 견적 요청에서도 연결되지 않습니다. 진행 중인 견적과 예약은 그대로 유지됩니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_CHAT_ROOM),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.CHAT_ROOM_ACCESS_DENIED)
            }
    )
    ResponseEntity<ApiResponse<Void>> block(
            @PathVariable Long roomId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "차단 해제", description = "내가 한 차단만 풉니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_CHAT_ROOM),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.CHAT_ROOM_ACCESS_DENIED)
            }
    )
    ResponseEntity<ApiResponse<Void>> unblock(
            @PathVariable Long roomId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "대화 신고", description = "상대를 신고합니다. 관리자가 이 채팅방의 대화를 볼 수 있습니다. 차단은 따로 해야 합니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_CHAT_ROOM),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.CHAT_ROOM_ACCESS_DENIED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.DUPLICATE_CHAT_REPORT)
            }
    )
    ResponseEntity<ApiResponse<Void>> report(
            @PathVariable Long roomId,
            @RequestBody @Valid ChatReportRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "읽음 처리", description = "채팅방의 읽지 않은 메시지를 모두 읽음 처리합니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    description = "처리 성공"
            )
    )
    ResponseEntity<ApiResponse<Void>> markAsRead(
            @PathVariable Long roomId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

}
