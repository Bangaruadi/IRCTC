package com.an.cob.ms.rail.entity;

import lombok.*;

import java.io.Serializable;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ProcessedWebhookId implements Serializable {
    private String provider;
    private String providerEventId;
}