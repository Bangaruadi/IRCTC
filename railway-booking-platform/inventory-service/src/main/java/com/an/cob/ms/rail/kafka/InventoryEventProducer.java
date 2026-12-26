package com.an.cob.ms.rail.kafka;

import com.an.cob.ms.rail.dto.*;
import com.an.cob.ms.rail.entity.QuotaInventory;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryEventProducer {

    public static final String EVENT_INVENTORY_UPDATED = "InventoryUpdated";
    public static final String EVENT_SEAT_RELEASED = "SeatReleased";

    private static final String PRODUCER_NAME = "inventory-service";
    private static final String CORRELATION_ID_KEY = "X-Correlation-ID";

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public void publishInventoryUpdated(
            QuotaInventory quotaInventory,
            String reason,
            String bookingId) {

        String correlationId = resolveCorrelationId();

        InventoryUpdatedEvent payload = new InventoryUpdatedEvent(
                quotaInventory.getTrainNo(),
                quotaInventory.getJourneyDate(),
                quotaInventory.getTravelClass(),
                quotaInventory.getQuota(),
                quotaInventory.getAvailableSeats(),
                quotaInventory.getHeldSeats(),
                quotaInventory.getBookedSeats(),
                quotaInventory.getWaitlistCount(),
                reason,
                bookingId,
                Instant.now()
        );

        String aggregateKey = quotaInventory.getTrainNo() + ":" + quotaInventory.getJourneyDate();

        DomainEvent event = DomainEvent.of(
                EVENT_INVENTORY_UPDATED,
                PRODUCER_NAME,
                correlationId,
                aggregateKey,
                objectMapper.valueToTree(payload)
        );

        eventPublisher.publishEvent(event);
    }

    public void publishSeatReleased(
            String lockId,
            String bookingId,
            String trainNo,
            LocalDate journeyDate,
            TravelClass travelClass,
            QuotaType quota,
            List<String> releasedSeats,
            String reason) {

        String correlationId = resolveCorrelationId();

        SeatReleasedEvent payload = new SeatReleasedEvent(
                lockId,
                bookingId,
                trainNo,
                journeyDate,
                travelClass,
                quota,
                releasedSeats,
                reason,
                Instant.now()
        );

        String aggregateKey = trainNo + ":" + journeyDate;

        DomainEvent event = DomainEvent.of(
                EVENT_SEAT_RELEASED,
                PRODUCER_NAME,
                correlationId,
                aggregateKey,
                objectMapper.valueToTree(payload)
        );

        eventPublisher.publishEvent(event);
    }

    private String resolveCorrelationId() {
        String mdcValue = MDC.get(CORRELATION_ID_KEY);
        return StringUtils.isNotBlank(mdcValue)
                ? mdcValue
                : UUID.randomUUID().toString();
    }
}