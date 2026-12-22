package kr.co.isajjim.domains.user.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.user.application.dto.response.UserInfoResponse;
import kr.co.isajjim.domains.user.application.response.UserResponse;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.security.constant.SocialProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserEntity u where u.id = :id")
    Optional<UserEntity> findByIdForUpdate(@Param("id") Long id);

    @Query("select new kr.co.isajjim.domains.user.persistence.repository.UserAccess(u.role, u.status) " +
            "from UserEntity u where u.id = :id")
    Optional<UserAccess> findAccessById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select new kr.co.isajjim.domains.user.persistence.repository.UserProfile(u.id, u.name, u.profileImageUrl)
            from UserEntity u where u.id in (:first, :second) and u.status = :status order by u.id
            """)
    List<UserProfile> findParticipantsForUpdate(@Param("first") Long first, @Param("second") Long second,
                                                @Param("status") UserStatus status);

    @Query("select u.name, u.profileImageUrl from UserEntity u where u.id = :id")
    Optional<UserInfoResponse> findInfoById(@Param("id") Long id);

    @Query("select u.name from UserEntity u where u.id = :id")
    Optional<String> findDisplayName(@Param("id") Long id);

    Optional<UserEntity> findBySocialProviderAndSocialId(SocialProvider socialProvider, String socialId);

    @Query("""
            SELECT new kr.co.isajjim.domains.user.application.response.UserResponse(
                u.id, u.name, u.email, u.role, u.socialProvider, u.status, u.profileImageUrl, u.createdDate)
            FROM UserEntity u
            WHERE (:role IS NULL OR u.role = :role)
            AND (:keyword IS NULL
                OR u.name LIKE CONCAT('%', :keyword, '%')
                OR u.email LIKE CONCAT('%', :keyword, '%'))
            """)
    Page<UserResponse> search(
            @Param("role") Role role,
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
