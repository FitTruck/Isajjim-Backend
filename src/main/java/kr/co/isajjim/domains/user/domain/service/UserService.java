package kr.co.isajjim.domains.user.domain.service;

import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserProfile;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.constant.SocialProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    public String getDisplayName(Long id) {
        return userRepository.findDisplayName(id).orElse("이삿찜");
    }

    public UserEntity getUserById(Long userId) {
        return getOrThrow(userId);
    }

    // 인증을 마친 사용자의 ID만 연결하는 신규 견적과 결제 주문에 사용한다.
    public UserEntity getReference(Long userId) {
        return userRepository.getReferenceById(userId);
    }

    public Page<UserEntity> getList(Role role, String keyword, Pageable pageable) {
        return userRepository.search(role, normalizeKeyword(keyword), pageable);
    }

    private String normalizeKeyword(String keyword) {
        return (keyword == null || keyword.isBlank()) ? null : keyword.trim();
    }

    public UserEntity getUserForUpdate(Long userId) {
        return userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_USER));
    }

    public UserProfile lockChatParticipants(Long myId, Long targetId) {
        var users = userRepository.findParticipantsForUpdate(myId, targetId, UserStatus.ACTIVE);
        if (users.size() != 2) {
            throw new BaseException(ResponseCode.NOT_FOUND_USER);
        }
        return users.get(0).id().equals(targetId) ? users.get(0) : users.get(1);
    }

    public Map<Long, UserEntity> getUserMapByIds(List<Long> userIds) {
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(UserEntity::getId, u -> u));
    }

    @Transactional
    public void updateSocialRefreshToken(Long userId, String token) {
        UserEntity user = getOrThrow(userId);
        user.updateSocialRefreshToken(token);
        userRepository.save(user); // Force update to ensure persistence
    }

    public void updateRole(UserEntity user, Role role) {
        user.updateRole(role);
    }

    public Optional<UserEntity> findBySocialProviderAndSocialId(SocialProvider provider, String socialId) {
        return userRepository.findBySocialProviderAndSocialId(provider, socialId);
    }

    @Transactional
    public UserEntity getOrSaveUser(String name, SocialProvider provider, String socialId, String email, UserStatus status) {
        return userRepository
                .findBySocialProviderAndSocialId(provider, socialId)
                .orElseGet(() -> userRepository.save(
                        UserEntity.socialSignup(
                                name,
                                email,
                                provider,
                                socialId,
                                status
                        )
                ));
    }

    @Transactional
    public void completeSignup(Long userId) {
        UserEntity user = getOrThrow(userId);
        user.completeSignup();
    }

    @Transactional
    public void updateName(Long userId, String name) {
        UserEntity user = getOrThrow(userId);
        user.updateName(name);
    }

    @Transactional
    public void updateProfileImage(Long userId, String imageUrl) {
        UserEntity user = getOrThrow(userId);
        user.updateProfileImage(imageUrl);
    }

    @Transactional
    public String deleteProfileImage(Long userId) {
        UserEntity user = getOrThrow(userId);
        String imageUrl = user.getProfileImageUrl();
        user.deleteProfileImage();
        return imageUrl;
    }

    public void deleteUser(UserEntity user) {
        userRepository.delete(user);
    }

    /* HELPER METHOD */
    private UserEntity getOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_USER));
    }
}
