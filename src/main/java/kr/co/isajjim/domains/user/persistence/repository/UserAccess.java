package kr.co.isajjim.domains.user.persistence.repository;

import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;

public record UserAccess(Role role, UserStatus status) {
}
