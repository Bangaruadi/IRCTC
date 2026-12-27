package com.an.cob.ms.rail.entity;

import lombok.*;

import java.io.Serializable;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class BookingIdempotencyId implements Serializable {
    private String userId;
    private String idempotencyKey;
}