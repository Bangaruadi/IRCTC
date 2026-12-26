package com.an.cob.ms.rail.config;


import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.*;
import com.an.cob.ms.rail.repository.*;
import com.an.cob.ms.rail.service.RedisLockAndCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads all active stations into Redis ZSET on startup for sub-10ms autocomplete.
 * Optionally seeds sample Indian Railways stations, trains, routes, fares, and seat maps when DB is empty.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StationAutocompleteAndDataLoader implements ApplicationRunner {

    private final StationRepository stationRepository;
    private final TrainRepository trainRepository;
    private final RouteStopRepository routeStopRepository;
    private final TrainFareRepository trainFareRepository;
    private final TrainRunRepository trainRunRepository;
    private final QuotaInventoryRepository quotaInventoryRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final RedisLockAndCacheService redisService;
    private final InventoryProperties properties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (properties.isSeedSampleData() && stationRepository.count() == 0) {
            seedSampleRailData();
        }
        List<Station> activeStations = stationRepository.findByActiveTrue();
        redisService.loadStationAutocomplete(activeStations);
    }

    private void seedSampleRailData() {
        log.info("[inventory-service] Seeding initial Indian Railways sample stations, trains, routes, and seats...");

        List<Station> stations = List.of(
                Station.builder().stationCode("NDLS").name("New Delhi").city("New Delhi").state("Delhi").zone("NR").build(),
                Station.builder().stationCode("KOTA").name("Kota Junction").city("Kota").state("Rajasthan").zone("WCR").build(),
                Station.builder().stationCode("BRC").name("Vadodara Junction").city("Vadodara").state("Gujarat").zone("WR").build(),
                Station.builder().stationCode("MMCT").name("Mumbai Central").city("Mumbai").state("Maharashtra").zone("WR").build(),
                Station.builder().stationCode("SC").name("Secunderabad Junction").city("Hyderabad").state("Telangana").zone("SCR").build(),
                Station.builder().stationCode("SBC").name("KSR Bengaluru").city("Bengaluru").state("Karnataka").zone("SWR").build()
        );
        stationRepository.saveAll(stations);

        Train rajdhani = Train.builder()
                .trainNo("12952")
                .name("Mumbai Tejas Rajdhani Express")
                .trainType("RAJDHANI")
                .sourceStationCode("NDLS")
                .destinationStationCode("MMCT")
                .runningDaysMask(127)
                .build();
        trainRepository.save(rajdhani);

        List<RouteStop> stops = List.of(
                RouteStop.builder().trainNo("12952").stationCode("NDLS").stopOrder(0)
                        .departureTime(LocalTime.of(16, 55)).haltMinutes(0).distanceKm(0).dayOffset(0).platform("3").build(),
                RouteStop.builder().trainNo("12952").stationCode("KOTA").stopOrder(1)
                        .arrivalTime(LocalTime.of(21, 30)).departureTime(LocalTime.of(21, 40))
                        .haltMinutes(10).distanceKm(465).dayOffset(0).platform("2").build(),
                RouteStop.builder().trainNo("12952").stationCode("BRC").stopOrder(2)
                        .arrivalTime(LocalTime.of(3, 45)).departureTime(LocalTime.of(3, 55))
                        .haltMinutes(10).distanceKm(992).dayOffset(1).platform("1").build(),
                RouteStop.builder().trainNo("12952").stationCode("MMCT").stopOrder(3)
                        .arrivalTime(LocalTime.of(8, 35)).haltMinutes(0).distanceKm(1386).dayOffset(1).platform("5").build()
        );
        routeStopRepository.saveAll(stops);

        trainFareRepository.saveAll(List.of(
                TrainFare.builder().trainNo("12952").travelClass(TravelClass.AC_3A)
                        .baseFarePerKm(BigDecimal.valueOf(1.65)).minBaseFare(BigDecimal.valueOf(500))
                        .reservationCharge(BigDecimal.valueOf(40)).superfastCharge(BigDecimal.valueOf(45))
                        .gstPercent(BigDecimal.valueOf(5.0)).build(),
                TrainFare.builder().trainNo("12952").travelClass(TravelClass.AC_2A)
                        .baseFarePerKm(BigDecimal.valueOf(2.40)).minBaseFare(BigDecimal.valueOf(750))
                        .reservationCharge(BigDecimal.valueOf(50)).superfastCharge(BigDecimal.valueOf(45))
                        .gstPercent(BigDecimal.valueOf(5.0)).build()
        ));

        // Seed 3 upcoming daily runs with B1 (AC_3A, 16 berths) and A1 (AC_2A, 8 berths)
        BerthType[] ac3Pattern = {BerthType.LB, BerthType.MB, BerthType.UB, BerthType.LB, BerthType.MB, BerthType.UB, BerthType.SL, BerthType.SU};
        BerthType[] ac2Pattern = {BerthType.LB, BerthType.UB, BerthType.LB, BerthType.UB, BerthType.LB, BerthType.UB, BerthType.SL, BerthType.SU};

        for (int day = 0; day < 3; day++) {
            LocalDate runDate = LocalDate.now().plusDays(day);
            trainRunRepository.save(TrainRun.builder()
                    .trainNo("12952")
                    .journeyDate(runDate)
                    .status(TrainRunStatus.SCHEDULED)
                    .totalStops(stops.size())
                    .build());

            quotaInventoryRepository.save(QuotaInventory.builder()
                    .trainNo("12952").journeyDate(runDate)
                    .travelClass(TravelClass.AC_3A).quota(QuotaType.GN)
                    .totalSeats(16).availableSeats(16).build());

            quotaInventoryRepository.save(QuotaInventory.builder()
                    .trainNo("12952").journeyDate(runDate)
                    .travelClass(TravelClass.AC_2A).quota(QuotaType.GN)
                    .totalSeats(8).availableSeats(8).build());

            List<SeatAllocation> seats = new ArrayList<>();
            for (int i = 1; i <= 16; i++) {
                seats.add(SeatAllocation.builder()
                        .trainNo("12952").journeyDate(runDate)
                        .travelClass(TravelClass.AC_3A).quota(QuotaType.GN)
                        .coach("B1").seatNo(i)
                        .berthType(ac3Pattern[(i - 1) % ac3Pattern.length])
                        .status(SeatStatus.AVAILABLE)
                        .build());
            }

            for (int i = 1; i <= 8; i++) {
                seats.add(SeatAllocation.builder()
                        .trainNo("12952").journeyDate(runDate)
                        .travelClass(TravelClass.AC_2A).quota(QuotaType.GN)
                        .coach("A1").seatNo(i)
                        .berthType(ac2Pattern[(i - 1) % ac2Pattern.length])
                        .status(SeatStatus.AVAILABLE)
                        .build());
            }

            seatAllocationRepository.saveAll(seats);
        }

        log.info("[inventory-service] Sample rail data seeded successfully.");
    }
}
