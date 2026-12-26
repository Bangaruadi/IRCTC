package com.an.cob.ms.rail.repository;


import com.an.cob.ms.rail.entity.Station;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StationRepository extends JpaRepository<Station, String> {

    List<Station> findByActiveTrue();

    @Query("""
            SELECT s FROM Station s
            WHERE s.active = true
              AND (LOWER(s.stationCode) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(s.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(s.city) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY s.stationCode ASC
            """)
    List<Station> searchStations(@Param("q") String query);
}