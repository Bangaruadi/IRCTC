package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.service.TrainSearchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class TrainSearchController {

    private final TrainSearchService trainSearchService;

    @GetMapping("/stations/search")
    public ResponseEntity<List<StationDto>> searchStations(@RequestParam("q") String query) {
        return ResponseEntity.ok(trainSearchService.autocompleteStations(query));
    }

    @GetMapping("/stations/{code}")
    public ResponseEntity<StationDetailDto> getStationDetail(@PathVariable("code") String code) {
        return ResponseEntity.ok(trainSearchService.getStationDetail(code));
    }

    @GetMapping("/trains/search")
    public ResponseEntity<PageResponse<TrainSearchItemDto>> searchTrains(@Valid @ModelAttribute TrainSearchQuery query) {
        return ResponseEntity.ok(trainSearchService.searchTrains(query));
    }

    @GetMapping("/trains/between-stations")
    public ResponseEntity<List<ConnectingTrainDto>> findTrainsBetweenStations(
            @RequestParam("from") String from,
            @RequestParam("to") String to) {
        return ResponseEntity.ok(trainSearchService.findTrainsBetweenStations(from, to));
    }

    @GetMapping("/trains/{trainNo}")
    public ResponseEntity<TrainDetailDto> getTrainDetail(@PathVariable("trainNo") String trainNo) {
        return ResponseEntity.ok(trainSearchService.getTrainDetail(trainNo));
    }

    @GetMapping("/trains/{trainNo}/route")
    public ResponseEntity<List<RouteStopDto>> getTrainRoute(@PathVariable("trainNo") String trainNo) {
        return ResponseEntity.ok(trainSearchService.getTrainRoute(trainNo));
    }

    @GetMapping("/trains/{trainNo}/fare")
    public ResponseEntity<FareDto> calculateFare(
            @PathVariable("trainNo") String  trainNo,
            @RequestParam("from") String from,
            @RequestParam("to") String to,
            @RequestParam("class") TravelClass travelClass,
            @RequestParam(value = "quota",defaultValue = "GN") QuotaType quota){
        return ResponseEntity.ok(trainSearchService.calculateFare(trainNo,from,to,travelClass,quota));
    }
}