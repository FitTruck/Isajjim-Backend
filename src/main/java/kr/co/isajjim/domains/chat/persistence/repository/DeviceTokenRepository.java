package kr.co.isajjim.domains.chat.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.chat.domain.constant.DeviceType;
import kr.co.isajjim.domains.chat.persistence.entity.DeviceToken;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DeviceToken> findByToken(String token);

    List<DeviceToken> findByUserIdAndIdGreaterThanOrderById(Long userId, Long id, Limit limit);

    @Modifying
    @Query("delete from DeviceToken d where d.userId = :userId and d.token = :token and d.deviceType = :type")
    void deleteToken(@Param("userId") Long userId, @Param("token") String token, @Param("type") DeviceType type);

    @Modifying
    @Query("delete from DeviceToken d where d.userId = :userId and d.token in :tokens")
    void deleteInvalid(@Param("userId") Long userId, @Param("tokens") List<String> tokens);

    @Modifying
    @Query("delete from DeviceToken d where d.userId = :userId")
    void deleteTokensFor(@Param("userId") Long userId);
}
