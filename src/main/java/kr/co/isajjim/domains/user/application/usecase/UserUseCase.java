package kr.co.isajjim.domains.user.application.usecase;

import kr.co.isajjim.domains.user.application.dto.response.UserInfoResponse;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.infra.s3.domain.constant.S3Folder;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserUseCase {

    private final UserService userService;
    private final S3Service s3Service;

    public UserInfoResponse getMyInfo(Long userId) {
        return userService.getMyInfo(userId);
    }

    @Transactional
    public void updateName(Long userId, String name) {
        userService.updateName(userId, name);
    }

    @Transactional
    public void updateProfileImage(Long userId, String imageUrl) {
        s3Service.validateFileUrl(imageUrl, S3Folder.PROFILE, userId);
        userService.updateProfileImage(userId, imageUrl);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void deleteProfileImage(Long userId) {
        String imageUrl = userService.deleteProfileImage(userId);
        if (imageUrl != null) {
            s3Service.deleteProfileImage(userId, imageUrl);
        }
    }
}
