package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.dto.ConcessionCardType;
import com.an.cob.ms.rail.entity.ConcessionCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConcessionCardRepository extends JpaRepository<ConcessionCard, String> {
    List<ConcessionCard> findByUserIdOrderByCreatedAtDesc(String userId);
    boolean existsByUserIdAndCardType(String userId, ConcessionCardType cardType);
}