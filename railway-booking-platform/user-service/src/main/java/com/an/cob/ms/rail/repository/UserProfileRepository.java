package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.dto.UserStatus;
import com.an.cob.ms.rail.entity.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserProfileRepository extends JpaRepository<UserProfile, String> {
    Optional<UserProfile> findByUserIdAndStatus(String userId, UserStatus status);

    boolean existsByEmailAndUserIdNot(String email, String userId);

    boolean existsByMobileAndUserIdNot(String mobile, String userId);
}
