package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.UserCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserCredentialRepository extends JpaRepository<UserCredential, Long> {

    Optional<UserCredential> findByEmail(String email);

    Optional<UserCredential> findByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByMobile(String mobile);

    Optional<UserCredential> findByMobile(String mobile);

    Optional<UserCredential> findByPublicId(String publicId);

    boolean existsByEmailAndPublicIdNot(String email,String publicId);

    boolean existsByMobileAndPublicIdNot(String mobile,String publicId);
}
