package com.an.cob.ms.rail.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pnr_sequence")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PnrSequence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "seq_id")
    private Long seqId;
}