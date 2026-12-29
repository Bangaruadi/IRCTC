package com.an.cob.ms.rail.repository;

import com.an.cob.ms.rail.entity.ReconciliationRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ReconciliationRecordRepository extends JpaRepository<ReconciliationRecord, String> {
    List<ReconciliationRecord> findByRunDate(LocalDate runDate);
}