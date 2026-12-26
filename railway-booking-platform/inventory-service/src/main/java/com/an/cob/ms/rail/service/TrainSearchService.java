package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.*;
import com.an.cob.ms.rail.exception.BusinessRuleException;
import com.an.cob.ms.rail.exception.ResourceNotFoundException;
import com.an.cob.ms.rail.repository.*;
import com.an.cob.ms.rail.util.SegmentBitmaskUtil;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class TrainSearchService {

    private static final int MAX_AUTOCOMPLETE_RESULTS = 10;

    private final StationRepository stationRepository;
    private final TrainRepository trainRepository;
    private final RouteStopRepository routeStopRepository;
    private final TrainFareRepository trainFareRepository;
    private final QuotaInventoryRepository quotaInventoryRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final RedisLockAndCacheService redisService;
    private final ObjectMapper objectMapper;

    // ========================================================================
    // Station APIs
    // ========================================================================

    public List<StationDto> autocompleteStations(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        Optional<List<String>> redisCodes = redisService.autocompleteStationCodes(query, MAX_AUTOCOMPLETE_RESULTS);
        if (redisCodes.isPresent() && !redisCodes.get().isEmpty()) {
            List<String> codes = redisCodes.get();
            Map<String, Station> byCode = stationRepository.findAllById(codes).stream()
                    .filter(Station::isActive)
                    .collect(Collectors.toMap(Station::getStationCode, Function.identity()));
            return codes.stream()
                    .map(byCode::get)
                    .filter(s -> s != null)
                    .map(StationDto::from)
                    .toList();
        }

        // Fallback to DB if Redis ZSET is empty or Redis is unavailable (Fail-Open)
        return stationRepository.searchStations(query.trim()).stream()
                .limit(MAX_AUTOCOMPLETE_RESULTS)
                .map(StationDto::from)
                .toList();
    }

    public StationDetailDto getStationDetail(String stationCode) {
        String code = stationCode.trim().toUpperCase();
        Station station = stationRepository.findById(code)
                .orElseThrow(() -> new ResourceNotFoundException("Station not found: " + code));

        List<RouteStop> stops = routeStopRepository.findByStationCode(code);
        List<String> trainNos = stops.stream().map(RouteStop::getTrainNo).distinct().toList();
        Map<String, Train> trainsByNo = trainRepository.findByTrainNoInAndActiveTrue(trainNos).stream()
                .collect(Collectors.toMap(Train::getTrainNo, Function.identity()));

        List<StationDetailDto.HaltingTrainSummary> haltingTrains = stops.stream()
                .filter(stop -> trainsByNo.containsKey(stop.getTrainNo()))
                .map(stop -> {
                    Train train = trainsByNo.get(stop.getTrainNo());
                    return new StationDetailDto.HaltingTrainSummary(
                            train.getTrainNo(),
                            train.getName(),
                            train.getTrainType(),
                            stop.getArrivalTime(),
                            stop.getDepartureTime(),
                            stop.getHaltMinutes(),
                            stop.getPlatform()
                    );
                })
                .sorted(Comparator.comparing(
                        t -> t.departureTime() != null ? t.departureTime() : LocalTime.MAX))
                .toList();

        return new StationDetailDto(
                station.getStationCode(),
                station.getName(),
                station.getCity(),
                station.getState(),
                station.getZone(),
                haltingTrains
        );
    }

    // ========================================================================
    // Train Search & Schedule APIs
    // ========================================================================

    /**
     * L1 Cache-Aside search with Fail-Open behavior:
     * - Checks Redis L1 cache ({code search:{from}:{to}:{date}:{class}:{quota}})
     * - On miss or Redis outage, queries DB using bitwise segment occupancy
     * - Sets {@code AvailabilityDto.accurate = false} whenever Redis is unavailable
     */
    public PageResponse<TrainSearchItemDto> searchTrains(TrainSearchQuery query) {
        String from = query.getFrom().trim().toUpperCase();
        String to = query.getTo().trim().toUpperCase();
        if (from.equals(to)) {
            throw new BusinessRuleException("Origin and destination stations must be different");
        }

        QuotaType quota = query.getQuota() != null ? query.getQuota() : QuotaType.GN;
        String cacheKey = redisService.searchCacheKey(
                from, to, query.getDate(), query.getTravelClass(), quota);

        RedisLockAndCacheService.CacheLookup lookup = redisService.getCachedSearch(cacheKey);
        if (lookup.hit()) {
            try {
                List<TrainSearchItemDto> cached = objectMapper.readValue(
                        lookup.value(), new TypeReference<>() {
                        });
                return PageResponse.of(cached, query.getPage(), query.getSize());
            } catch (Exception ex) {
                log.warn("[inventory-service] Failed to deserialize cached search result for key={}: {}",
                        cacheKey, ex.getMessage());
            }
        }

        boolean accurate = lookup.redisAvailable();
        List<TrainSearchItemDto> results = computeTrainSearchResults(
                from, to, query.getDate(), query.getTravelClass(), quota, accurate);

        if (lookup.redisAvailable()) {
            try {
                redisService.putCachedSearch(cacheKey, objectMapper.writeValueAsString(results));
            } catch (Exception ex) {
                log.warn("[inventory-service] Failed to serialize search results for cache key={}: {}",
                        cacheKey, ex.getMessage());
            }
        }

        return PageResponse.of(results, query.getPage(), query.getSize());
    }

    public TrainDetailDto getTrainDetail(String trainNo) {
        Train train = trainRepository.findById(trainNo)
                .orElseThrow(() -> new ResourceNotFoundException("Train not found: " + trainNo));
        List<RouteStopDto> route = getTrainRoute(trainNo);

        return new TrainDetailDto(
                train.getTrainNo(),
                train.getName(),
                train.getTrainType(),
                train.getSourceStationCode(),
                train.getDestinationStationCode(),
                train.getRunningDaysMask(),
                train.isActive(),
                route
        );
    }

    public List<RouteStopDto> getTrainRoute(String trainNo) {
        if (!trainRepository.existsById(trainNo)) {
            throw new ResourceNotFoundException("Train not found: " + trainNo);
        }

        List<RouteStop> stops = routeStopRepository.findByTrainNoOrderByStopOrderAsc(trainNo);
        List<String> stationCodes = stops.stream().map(RouteStop::getStationCode).distinct().toList();
        Map<String, String> stationNames = stationRepository.findAllById(stationCodes).stream()
                .collect(Collectors.toMap(Station::getStationCode, Station::getName));

        return stops.stream()
                .map(stop -> RouteStopDto.from(stop, stationNames.getOrDefault(stop.getStationCode(), stop.getStationCode())))
                .toList();
    }

    public FareDto calculateFare(
            String trainNo,
            String fromStation,
            String toStation,
            TravelClass travelClass,
            QuotaType quota) {
        if (!trainRepository.existsById(trainNo)) {
            throw new ResourceNotFoundException("Train not found: " + trainNo);
        }
        String from = fromStation.trim().toUpperCase();
        String to = toStation.trim().toUpperCase();
        QuotaType effectiveQuota = quota != null ? quota : QuotaType.GN;

        RouteStop fromStop = routeStopRepository.findByTrainNoAndStationCode(trainNo, from)
                .orElseThrow(() -> new ResourceNotFoundException("Station " + from + " is not on route of train " + trainNo));
        RouteStop toStop = routeStopRepository.findByTrainNoAndStationCode(trainNo, to)
                .orElseThrow(() -> new ResourceNotFoundException("Station " + to + " is not on route of train " + trainNo));

        if (fromStop.getStopOrder() >= toStop.getStopOrder()) {
            throw new BusinessRuleException("Origin station must precede destination station on train route");
        }

        TrainFare fareRule = trainFareRepository.findByTrainNoAndTravelClass(trainNo, travelClass)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Fare rule not found for train " + trainNo + " class " + travelClass));

        int distanceKm = Math.max(1, toStop.getDistanceKm() - fromStop.getDistanceKm());
        BigDecimal computedBase = fareRule.getBaseFarePerKm()
                .multiply(BigDecimal.valueOf(distanceKm))
                .max(fareRule.getMinBaseFare())
                .setScale(2, RoundingMode.HALF_UP);

        // Apply standard IRCTC Tatkal surcharge (30% on base fare for TQ/PT)
        if (effectiveQuota == QuotaType.TQ || effectiveQuota == QuotaType.PT) {
            computedBase = computedBase.multiply(BigDecimal.valueOf(1.30)).setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal reservation = fareRule.getReservationCharge().setScale(2, RoundingMode.HALF_UP);
        BigDecimal superfast = fareRule.getSuperfastCharge().setScale(2, RoundingMode.HALF_UP);
        BigDecimal subTotal = computedBase.add(reservation).add(superfast);
        BigDecimal tax = subTotal.multiply(fareRule.getGstPercent())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = subTotal.add(tax).setScale(2, RoundingMode.HALF_UP);

        return new FareDto(
                trainNo,
                from,
                to,
                distanceKm,
                travelClass,
                effectiveQuota,
                computedBase,
                reservation,
                superfast,
                tax,
                total
        );
    }

    public List<ConnectingTrainDto> findTrainsBetweenStations(String fromStation, String toStation) {
        String from = fromStation.trim().toUpperCase();
        String to = toStation.trim().toUpperCase();
        if (from.equals(to)) {
            throw new BusinessRuleException("Origin and destination stations must be different");
        }

        List<String> trainNos = routeStopRepository.findTrainNosBetweenStations(from, to);
        if (trainNos.isEmpty()) {
            return List.of();
        }

        List<Train> trains = trainRepository.findByTrainNoInAndActiveTrue(trainNos);
        List<ConnectingTrainDto> result = new ArrayList<>();
        for (Train train : trains) {
            RouteStop fromStop = routeStopRepository.findByTrainNoAndStationCode(train.getTrainNo(), from).orElse(null);
            RouteStop toStop = routeStopRepository.findByTrainNoAndStationCode(train.getTrainNo(), to).orElse(null);
            if (fromStop == null || toStop == null) {
                continue;
            }
            int duration = computeDurationMinutes(fromStop, toStop);
            int distance = Math.max(0, toStop.getDistanceKm() - fromStop.getDistanceKm());
            result.add(new ConnectingTrainDto(
                    train.getTrainNo(),
                    train.getName(),
                    train.getTrainType(),
                    from,
                    to,
                    fromStop.getDepartureTime(),
                    toStop.getArrivalTime(),
                    duration,
                    distance,
                    train.getRunningDaysMask()
            ));
        }

        result.sort(Comparator.comparing(
                t -> t.departureTime() != null ? t.departureTime() : LocalTime.MAX));
        return result;
    }

    // ========================================================================
    // Internal Helpers
    // ========================================================================

    private List<TrainSearchItemDto> computeTrainSearchResults(
            String from,
            String to,
            LocalDate date,
            TravelClass requestedClass,
            QuotaType quota,
            boolean accurate) {

        List<String> trainNos = routeStopRepository.findTrainNosBetweenStations(from, to);
        if (trainNos.isEmpty()) {
            return List.of();
        }

        DayOfWeek dayOfWeek = date.getDayOfWeek();
        int dayBit = 1 << (dayOfWeek.getValue() - 1);
        Instant now = Instant.now();

        List<Train> trains = trainRepository.findByTrainNoInAndActiveTrue(trainNos).stream()
                .filter(t -> (t.getRunningDaysMask() & dayBit) != 0)
                .toList();

        List<TrainSearchItemDto> items = new ArrayList<>();
        for (Train train : trains) {
            RouteStop fromStop = routeStopRepository.findByTrainNoAndStationCode(train.getTrainNo(), from).orElse(null);
            RouteStop toStop = routeStopRepository.findByTrainNoAndStationCode(train.getTrainNo(), to).orElse(null);
            if (fromStop == null || toStop == null) {
                continue;
            }

            long requestedSegmentMask = SegmentBitmaskUtil.buildSegmentMask(
                    fromStop.getStopOrder(), toStop.getStopOrder());

            List<QuotaInventory> quotas = requestedClass != null
                    ? quotaInventoryRepository.findByTrainNoAndJourneyDateAndTravelClassAndQuota(
                            train.getTrainNo(), date, requestedClass, quota)
                    .map(List::of).orElse(List.of())
                    : quotaInventoryRepository.findByTrainNoAndJourneyDate(train.getTrainNo(), date).stream()
                    .filter(q -> q.getQuota() == quota)
                    .toList();

            List<AvailabilityDto> availabilities = new ArrayList<>();
            for (QuotaInventory qi : quotas) {
                List<SeatAllocation> seats = seatAllocationRepository
                        .findByTrainNoAndJourneyDateAndTravelClassAndQuotaOrderByCoachAscSeatNoAsc(
                                train.getTrainNo(), date, qi.getTravelClass(), qi.getQuota());

                int segmentAvailable = 0;
                int activeHeld = 0;
                for (SeatAllocation seat : seats) {
                    boolean activeHold = seat.getStatus() == SeatStatus.HELD && !seat.isHoldExpired(now);
                    if (activeHold) {
                        activeHeld++;
                        continue;
                    }
                    if (SegmentBitmaskUtil.isAvailableForSegments(seat.getSegmentMask(), requestedSegmentMask)) {
                        segmentAvailable++;
                    }
                }

                String statusLabel = segmentAvailable > 0
                        ? "AVAILABLE-" + segmentAvailable
                        : "WL-" + (qi.getWaitlistCount() + 1);

                availabilities.add(new AvailabilityDto(
                        qi.getTravelClass(),
                        qi.getQuota(),
                        segmentAvailable,
                        activeHeld,
                        qi.getWaitlistCount(),
                        statusLabel,
                        accurate
                ));
            }

            items.add(new TrainSearchItemDto(
                    train.getTrainNo(),
                    train.getName(),
                    train.getTrainType(),
                    from,
                    to,
                    date,
                    fromStop.getDepartureTime(),
                    toStop.getArrivalTime(),
                    computeDurationMinutes(fromStop, toStop),
                    Math.max(0, toStop.getDistanceKm() - fromStop.getDistanceKm()),
                    availabilities
            ));
        }

        items.sort(Comparator.comparing(
                i -> i.departureTime() != null ? i.departureTime() : LocalTime.MAX));
        return items;
    }

    private int computeDurationMinutes(RouteStop fromStop, RouteStop toStop) {
        if (fromStop.getDepartureTime() == null || toStop.getArrivalTime() == null) {
            return 0;
        }

        int dayDiff = Math.max(0, toStop.getDayOffset() - fromStop.getDayOffset());
        long minutes = Duration.between(fromStop.getDepartureTime(), toStop.getArrivalTime()).toMinutes()
                + (dayDiff * 24L * 60L);

        return (int) Math.max(0, minutes);
    }
}
