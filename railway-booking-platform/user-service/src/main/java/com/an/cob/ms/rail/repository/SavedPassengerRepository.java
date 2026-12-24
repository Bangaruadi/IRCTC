package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.SavedPassenger;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SavedPassengerRepository extends JpaRepository<SavedPassenger, String> {
    List<SavedPassenger> findByUserIdOrderByCreatedAtAsc(String userId);

    Optional<SavedPassenger> findByPassengerIdAndUserId(String passengerId, String userId);

    long countByUserId(String userId);

    List<SavedPassenger> findByUserIdAndPassengerIdIn(String userId, Collection<String> passengerIds);
}
