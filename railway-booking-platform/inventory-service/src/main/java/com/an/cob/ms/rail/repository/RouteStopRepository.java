package com.an.cob.ms.rail.repository;


import com.an.cob.ms.rail.entity.RouteStop;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RouteStopRepository extends JpaRepository<RouteStop, Long> {

    List<RouteStop> findByTrainNoOrderByStopOrderAsc(String trainNo);

    Optional<RouteStop> findByTrainNoAndStationCode(String trainNo, String stationCode);

    List<RouteStop> findByStationCode(String stationCode);

    /**
     * Finds all train numbers that halt at both {@code fromStation} and {@code toStation}
     * with {@code fromStop.stopOrder < toStop.stopOrder}.
     */
    @Query("""
            SELECT r1.trainNo FROM RouteStop r1
            JOIN RouteStop r2 ON r1.trainNo = r2.trainNo
            WHERE r1.stationCode = :fromStation
              AND r2.stationCode = :toStation
              AND r1.stopOrder < r2.stopOrder
            """)
    List<String> findTrainNosBetweenStations(
            @Param("fromStation") String fromStation,
            @Param("toStation") String toStation);
}