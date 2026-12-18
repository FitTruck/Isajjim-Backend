package kr.co.isajjim.domains.chat.domain.service;

import kr.co.isajjim.domains.chat.domain.constant.DeviceType;
import kr.co.isajjim.domains.chat.persistence.entity.DeviceToken;
import kr.co.isajjim.domains.chat.persistence.repository.DeviceTokenRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DeviceTokenService {

    private final DeviceTokenRepository deviceTokenRepository;

    @Transactional
    public void registerDeviceToken(DeviceToken deviceToken) {
        deviceTokenRepository.findByToken(deviceToken.getToken()).ifPresentOrElse(existing -> {
            if (!existing.getToken().equals(deviceToken.getToken())) {
                throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
            }
            existing.reassign(deviceToken.getUserId(), deviceToken.getDeviceType());
        }, () -> deviceTokenRepository.save(deviceToken));
    }

    @Transactional
    public void unregisterDeviceToken(Long userId, String token, DeviceType deviceType) {
        deviceTokenRepository.deleteToken(userId, token, deviceType);
    }

    @Transactional
    public void unregisterAll(Long userId) {
        deviceTokenRepository.deleteTokensFor(userId);
    }

    @Transactional
    public void deleteInvalidTokens(Long userId, List<String> tokens) {
        if (!tokens.isEmpty()) {
            deviceTokenRepository.deleteInvalid(userId, tokens);
        }
    }
}
