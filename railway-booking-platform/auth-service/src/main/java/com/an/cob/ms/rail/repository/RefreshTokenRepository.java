package com.an.cob.ms.rail.repository;


import com.an.cob.ms.rail.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenId(String tokenId);

    List<RefreshToken> findByFamilyId(String familyId);

    List<RefreshToken> findByUserAndRevokedFalse(com.an.cob.ms.rail.entity.UserCredential user);
}
