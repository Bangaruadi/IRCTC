package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.Booking;
import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import com.an.cob.ms.rail.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final SecurityAuthorizationHelper securityHelper;

    @PostMapping("/initiate")
    public ResponseEntity<BookingResponse> initiateBooking(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request,
            Authentication authentication) {
        String userId = securityHelper.extractAuthenticatedUserId(authentication);
        BookingResponse response = bookingService.initiateBooking(userId, idempotencyKey, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<BookingResponse> getBooking(
            @PathVariable("bookingId") String bookingId,
            Authentication authentication) {
        Booking booking = bookingService.findBookingEntityOrThrow(bookingId);
        securityHelper.assertOwnerOrAdmin(booking.getUserId(), authentication);
        return ResponseEntity.ok(bookingService.getBooking(bookingId));
    }

    @GetMapping("/pnr/{pnr}")
    public ResponseEntity<BookingResponse> getBookingByPnr(
            @PathVariable("pnr") String pnr,
            Authentication authentication) {
        Booking booking = bookingService.findBookingByPnrOrThrow(pnr);
        securityHelper.assertOwnerOrAdmin(booking.getUserId(), authentication);
        return ResponseEntity.ok(bookingService.getBooking(booking.getBookingId()));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<PageResponse<BookingResponse>> getUserBookings(
            @PathVariable("userId") String userId,
            @RequestParam(name = "status", required = false) BookingStatus status,
            @RequestParam(name = "trainNo", required = false) String trainNo,
            @RequestParam(name = "fromDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(name = "toDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(
                bookingService.getUserBookings(userId, status, trainNo, fromDate, toDate, page, size));
    }

    @GetMapping("/upcoming/{userId}")
    public ResponseEntity<List<BookingResponse>> getUpcomingBookings(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(bookingService.getUpcomingBookings(userId));
    }

    @GetMapping("/{bookingId}/ticket")
    public ResponseEntity<TicketUriResponse> getTicketUri(
            @PathVariable("bookingId") String bookingId,
            Authentication authentication) {
        Booking booking = bookingService.findBookingEntityOrThrow(bookingId);
        securityHelper.assertOwnerOrAdmin(booking.getUserId(), authentication);
        return ResponseEntity.ok(bookingService.getTicketPresignedUrl(bookingId));
    }

    @GetMapping("/{bookingId}/passengers")
    public ResponseEntity<List<BookingPassengerDto>> getBookingPassengers(
            @PathVariable("bookingId") String bookingId,
            Authentication authentication) {
        Booking booking = bookingService.findBookingEntityOrThrow(bookingId);
        securityHelper.assertOwnerOrAdmin(booking.getUserId(), authentication);
        return ResponseEntity.ok(bookingService.getBookingPassengers(bookingId));
    }

    @PostMapping("/{bookingId}/abort")
    public ResponseEntity<BookingResponse> abortBooking(
            @PathVariable("bookingId") String bookingId,
            Authentication authentication) {
        Booking booking = bookingService.findBookingEntityOrThrow(bookingId);
        securityHelper.assertOwnerOrAdmin(booking.getUserId(), authentication);
        return ResponseEntity.ok(bookingService.abortBooking(bookingId));
    }

    @GetMapping("/{bookingId}/payment-status")
    public ResponseEntity<PaymentStatusResponse> getPaymentStatus(
            @PathVariable("bookingId") String bookingId,
            Authentication authentication) {
        Booking booking = bookingService.findBookingEntityOrThrow(bookingId);
        securityHelper.assertOwnerOrAdmin(booking.getUserId(), authentication);
        return ResponseEntity.ok(bookingService.getPaymentStatus(bookingId));
    }

    /**
     * Internal summary endpoint consumed by user-service's BookingServiceClient.
     */
    @GetMapping("/internal/user/{userId}/summary")
    public ResponseEntity<UserBookingHistorySummaryDto> getUserBookingHistorySummary(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(bookingService.getUserBookingHistorySummary(userId));
    }
}
