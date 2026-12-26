-- IRCTC Inventory Service - safe, repeatable local-development seed and timestamp repair
-- MySQL 8.0+/8.4. Run as a script with a user having CREATE/ALTER/UPDATE privileges.
-- Back up inventorydb before running. Existing invalid timestamps are replaced with repair time.
-- Existing bookings and inventory counts are preserved. No DROP TABLE or DELETE.
CREATE DATABASE IF NOT EXISTS inventorydb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE inventorydb;

CREATE TABLE IF NOT EXISTS stations (
 station_code VARCHAR(10) NOT NULL PRIMARY KEY, name VARCHAR(120) NOT NULL, city VARCHAR(80) NOT NULL,
 state VARCHAR(80) NOT NULL, zone VARCHAR(20) NOT NULL, active BIT(1) NOT NULL DEFAULT b'1',
 INDEX idx_station_name(name), INDEX idx_station_city(city)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS trains (
 train_no VARCHAR(10) NOT NULL PRIMARY KEY, name VARCHAR(120) NOT NULL, train_type VARCHAR(30) NOT NULL,
 source_station_code VARCHAR(10) NOT NULL, destination_station_code VARCHAR(10) NOT NULL,
 running_days_mask INT NOT NULL DEFAULT 127, active BIT(1) NOT NULL DEFAULT b'1'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS route_stops (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, train_no VARCHAR(10) NOT NULL, station_code VARCHAR(10) NOT NULL,
 stop_order INT NOT NULL, arrival_time TIME NULL, departure_time TIME NULL, halt_minutes INT NOT NULL DEFAULT 0,
 distance_km INT NOT NULL DEFAULT 0, day_offset INT NOT NULL DEFAULT 0, platform VARCHAR(10) NULL,
 UNIQUE KEY uk_route_train_order(train_no,stop_order), UNIQUE KEY uk_route_train_station(train_no,station_code),
 INDEX idx_route_station(station_code), INDEX idx_route_train(train_no,stop_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS train_fares (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, train_no VARCHAR(10) NOT NULL, travel_class VARCHAR(12) NOT NULL,
 base_fare_per_km DECIMAL(10,2) NOT NULL, min_base_fare DECIMAL(10,2) NOT NULL,
 reservation_charge DECIMAL(10,2) NOT NULL, superfast_charge DECIMAL(10,2) NOT NULL,
 gst_percent DECIMAL(5,2) NOT NULL, UNIQUE KEY uk_fare_train_class(train_no,travel_class)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS train_runs (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, train_no VARCHAR(10) NOT NULL, journey_date DATE NOT NULL,
 status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED', total_stops INT NOT NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 version BIGINT NOT NULL DEFAULT 0, UNIQUE KEY uk_train_run_date(train_no,journey_date),
 INDEX idx_train_run_date(journey_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS quota_inventory (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, train_no VARCHAR(10) NOT NULL, journey_date DATE NOT NULL,
 travel_class VARCHAR(12) NOT NULL, quota VARCHAR(10) NOT NULL, total_seats INT NOT NULL,
 available_seats INT NOT NULL, held_seats INT NOT NULL DEFAULT 0, booked_seats INT NOT NULL DEFAULT 0,
 waitlist_count INT NOT NULL DEFAULT 0, segment_mask BIGINT NOT NULL DEFAULT 0,
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 version BIGINT NOT NULL DEFAULT 0, UNIQUE KEY uk_quota_inv_key(train_no,journey_date,travel_class,quota),
 INDEX idx_quota_inv_lookup(train_no,journey_date,travel_class)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS seat_allocations (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, train_no VARCHAR(10) NOT NULL, journey_date DATE NOT NULL,
 travel_class VARCHAR(12) NOT NULL, quota VARCHAR(10) NOT NULL, coach VARCHAR(10) NOT NULL,
 seat_no INT NOT NULL, berth_type VARCHAR(10) NOT NULL, status VARCHAR(15) NOT NULL DEFAULT 'AVAILABLE',
 segment_mask BIGINT NOT NULL DEFAULT 0, pending_segment_mask BIGINT NOT NULL DEFAULT 0,
 lock_id VARCHAR(64) NULL, active_booking_id VARCHAR(64) NULL, locked_by_user_id VARCHAR(64) NULL,
 lock_expires_at DATETIME(6) NULL,
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 version BIGINT NOT NULL DEFAULT 0,
 UNIQUE KEY uk_seat_alloc_physical(train_no,journey_date,coach,seat_no),
 INDEX idx_seat_alloc_lookup(train_no,journey_date,travel_class,quota),
 INDEX idx_seat_alloc_lock_id(lock_id), INDEX idx_seat_alloc_booking(active_booking_id),
 INDEX idx_seat_alloc_expiry(status,lock_expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS waitlist_entries (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, pnr VARCHAR(20) NOT NULL, booking_id VARCHAR(64) NOT NULL,
 user_id VARCHAR(64) NOT NULL, passenger_id VARCHAR(64) NULL, train_no VARCHAR(10) NOT NULL,
 journey_date DATE NOT NULL, from_station VARCHAR(10) NOT NULL, to_station VARCHAR(10) NOT NULL,
 travel_class VARCHAR(12) NOT NULL, quota VARCHAR(10) NOT NULL, waitlist_position INT NOT NULL,
 status VARCHAR(15) NOT NULL DEFAULT 'WAITING',
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
 version BIGINT NOT NULL DEFAULT 0, UNIQUE KEY idx_waitlist_pnr(pnr),
 INDEX idx_waitlist_queue(train_no,journey_date,travel_class,quota,status,waitlist_position)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS processed_events (
 consumer_name VARCHAR(80) NOT NULL, event_id VARCHAR(64) NOT NULL, event_type VARCHAR(80) NOT NULL,
 processed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), PRIMARY KEY(consumer_name,event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Repair existing zero dates BEFORE altering column definitions.
-- This does not modify seat status, locks, booking IDs, masks, counts, or versions.
-- NULLIF compares datetime values; CAST avoids JDBC zero-date conversion.
UPDATE quota_inventory SET updated_at = CURRENT_TIMESTAMP(6)
 WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%';
UPDATE seat_allocations SET updated_at = CURRENT_TIMESTAMP(6)
 WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%';
UPDATE train_runs SET created_at = CURRENT_TIMESTAMP(6)
 WHERE CAST(created_at AS CHAR) LIKE '0000-00-00%';
UPDATE train_runs SET updated_at = CURRENT_TIMESTAMP(6)
 WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%';
UPDATE waitlist_entries SET created_at = CURRENT_TIMESTAMP(6)
 WHERE CAST(created_at AS CHAR) LIKE '0000-00-00%';
UPDATE waitlist_entries SET updated_at = CURRENT_TIMESTAMP(6)
 WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%';
UPDATE processed_events SET processed_at = CURRENT_TIMESTAMP(6)
 WHERE CAST(processed_at AS CHAR) LIKE '0000-00-00%';
-- Nullable lock_expires_at is intentionally NOT changed: NULL means no expiry.
-- If non-NULL zero lock expiry values exist, review their semantics before repair.

-- CREATE TABLE IF NOT EXISTS does not migrate existing tables. Normalize timestamp defaults.
ALTER TABLE quota_inventory MODIFY COLUMN updated_at DATETIME(6) NOT NULL
 DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE seat_allocations MODIFY COLUMN updated_at DATETIME(6) NOT NULL
 DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE train_runs MODIFY COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 MODIFY COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE waitlist_entries MODIFY COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 MODIFY COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6);
ALTER TABLE processed_events MODIFY COLUMN processed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

-- Static reference data: duplicates are skipped, existing edits are preserved.
INSERT IGNORE INTO stations(station_code,name,city,state,zone,active) VALUES
('NDLS','New Delhi','New Delhi','Delhi','NR',b'1'),
('KOTA','Kota Junction','Kota','Rajasthan','WCR',b'1'),
('BRC','Vadodara Junction','Vadodara','Gujarat','WR',b'1'),
('MMCT','Mumbai Central','Mumbai','Maharashtra','WR',b'1'),
('CSMT','Chhatrapati Shivaji Terminus','Mumbai','Maharashtra','CR',b'1'),
('PUNE','Pune Junction','Pune','Maharashtra','CR',b'1'),
('ADI','Ahmedabad Junction','Ahmedabad','Gujarat','WR',b'1'),
('JP','Jaipur Junction','Jaipur','Rajasthan','NWR',b'1'),
('NGP','Nagpur Junction','Nagpur','Maharashtra','CR',b'1'),
('SC','Secunderabad Junction','Hyderabad','Telangana','SCR',b'1'),
('BZA','Vijayawada Junction','Vijayawada','Andhra Pradesh','SCR',b'1'),
('VSKP','Visakhapatnam Junction','Visakhapatnam','Andhra Pradesh','ECOR',b'1'),
('MAS','MGR Chennai Central','Chennai','Tamil Nadu','SR',b'1'),
('SBC','KSR Bengaluru','Bengaluru','Karnataka','SWR',b'1'),
('HWH','Howrah Junction','Kolkata','West Bengal','ER',b'1'),
('CNB','Kanpur Central','Kanpur','Uttar Pradesh','NCR',b'1');
INSERT IGNORE INTO trains(train_no,name,train_type,source_station_code,destination_station_code,running_days_mask,active) VALUES
('12952','Mumbai Tejas Rajdhani Express','RAJDHANI','NDLS','MMCT',127,b'1'),
('12724','Telangana Express','SUPERFAST','NDLS','SC',127,b'1'),
('12628','Karnataka Express','SUPERFAST','NDLS','SBC',127,b'1'),
('12704','Falaknuma Express','SUPERFAST','SC','HWH',127,b'1');
INSERT IGNORE INTO route_stops(train_no,station_code,stop_order,arrival_time,departure_time,halt_minutes,distance_km,day_offset,platform) VALUES
('12952','NDLS',0,NULL,'16:55:00',0,0,0,'3'),('12952','KOTA',1,'21:30:00','21:40:00',10,465,0,'2'),
('12952','BRC',2,'03:45:00','03:55:00',10,992,1,'1'),('12952','MMCT',3,'08:35:00',NULL,0,1386,1,'5'),
('12724','NDLS',0,NULL,'16:00:00',0,0,0,'6'),('12724','NGP',1,'07:20:00','07:25:00',5,1094,1,'1'),
('12724','SC',2,'17:00:00',NULL,0,1669,1,'10'),
('12628','NDLS',0,NULL,'20:20:00',0,0,0,'8'),('12628','NGP',1,'12:30:00','12:40:00',10,1094,1,'2'),
('12628','SC',2,'22:15:00','22:25:00',10,1669,1,'4'),('12628','SBC',3,'12:00:00',NULL,0,2365,2,'1'),
('12704','SC',0,NULL,'15:55:00',0,0,0,'1'),('12704','BZA',1,'21:15:00','21:25:00',10,350,0,'6'),
('12704','VSKP',2,'03:30:00','03:50:00',20,700,1,'3'),('12704','HWH',3,'17:45:00',NULL,0,1545,1,'12');
INSERT IGNORE INTO train_fares(train_no,travel_class,base_fare_per_km,min_base_fare,reservation_charge,superfast_charge,gst_percent) VALUES
('12952','AC_3A',1.65,500,40,45,5),('12952','AC_2A',2.40,750,50,45,5),('12952','AC_1A',4.10,1200,60,75,5),
('12724','SL',0.65,180,20,30,0),('12724','AC_3A',1.50,450,40,45,5),('12724','AC_2A',2.20,680,50,45,5),
('12628','SL',0.65,180,20,30,0),('12628','AC_3A',1.55,450,40,45,5),('12628','AC_2A',2.25,700,50,45,5),
('12704','SL',0.60,160,20,30,0),('12704','AC_3A',1.45,420,40,45,5),('12704','AC_2A',2.15,650,50,45,5);

-- Four journey dates anchored to MySQL server CURDATE().
INSERT IGNORE INTO train_runs(train_no,journey_date,status,total_stops,version,created_at,updated_at)
SELECT t.train_no,DATE_ADD(CURDATE(),INTERVAL days.d DAY),'SCHEDULED',
 CASE WHEN t.train_no='12724' THEN 3 ELSE 4 END,0,CURRENT_TIMESTAMP(6),CURRENT_TIMESTAMP(6)
FROM trains t CROSS JOIN (SELECT 0 d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3) days
WHERE t.train_no IN ('12952','12724','12628','12704');

DROP TEMPORARY TABLE IF EXISTS seed_coach_templates;
CREATE TEMPORARY TABLE seed_coach_templates (
 train_no VARCHAR(10), travel_class VARCHAR(12), quota VARCHAR(10), coach VARCHAR(10), seat_count INT,
 berth_pattern VARCHAR(10), PRIMARY KEY(train_no,travel_class,quota,coach)
);
INSERT INTO seed_coach_templates VALUES
('12952','AC_3A','GN','B1',16,'AC3'),('12952','AC_3A','TQ','B2',4,'TQ'),
('12952','AC_2A','GN','A1',8,'AC2'),('12724','SL','GN','S1',16,'AC3'),
('12724','AC_3A','GN','B1',8,'AC3'),('12628','AC_3A','GN','B1',8,'AC3'),
('12628','SL','GN','S1',8,'AC3'),('12704','SL','GN','S1',8,'AC3'),
('12704','AC_3A','GN','B1',8,'AC3');

INSERT IGNORE INTO quota_inventory
(train_no,journey_date,travel_class,quota,total_seats,available_seats,held_seats,booked_seats,waitlist_count,segment_mask,updated_at,version)
SELECT c.train_no,DATE_ADD(CURDATE(),INTERVAL d.d DAY),c.travel_class,c.quota,
 SUM(c.seat_count),SUM(c.seat_count),0,0,0,0,CURRENT_TIMESTAMP(6),0
FROM seed_coach_templates c
CROSS JOIN (SELECT 0 d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3) d
GROUP BY c.train_no,d.d,c.travel_class,c.quota;

INSERT IGNORE INTO seat_allocations
(train_no,journey_date,travel_class,quota,coach,seat_no,berth_type,status,segment_mask,pending_segment_mask,version,updated_at)
SELECT c.train_no,DATE_ADD(CURDATE(),INTERVAL d.d DAY),c.travel_class,c.quota,c.coach,n.n,
 CASE c.berth_pattern
 WHEN 'AC2' THEN ELT(MOD(n.n-1,6)+1,'LB','UB','LB','UB','SL','SU')
 WHEN 'TQ' THEN ELT(MOD(n.n-1,4)+1,'LB','MB','UB','SL')
 ELSE ELT(MOD(n.n-1,8)+1,'LB','MB','UB','LB','MB','UB','SL','SU') END,
 'AVAILABLE',0,0,0,CURRENT_TIMESTAMP(6)
FROM seed_coach_templates c
CROSS JOIN (SELECT 0 d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3) d
CROSS JOIN (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL
 SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL
 SELECT 10 UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL
 SELECT 15 UNION ALL SELECT 16) n
WHERE n.n<=c.seat_count;
DROP TEMPORARY TABLE IF EXISTS seed_coach_templates;

-- Idempotent test booking; quota changes only when seat transitions AVAILABLE -> BOOKED.
START TRANSACTION;
UPDATE seat_allocations
SET status='BOOKED',segment_mask=1,active_booking_id='SEED-BKG-SEG0',version=version+1
WHERE train_no='12952' AND journey_date=DATE_ADD(CURDATE(),INTERVAL 1 DAY)
 AND travel_class='AC_3A' AND quota='GN' AND coach='B1' AND seat_no=16 AND status='AVAILABLE';
SET @seed_booked_rows := ROW_COUNT();
UPDATE quota_inventory
SET available_seats=available_seats-@seed_booked_rows,
 booked_seats=booked_seats+@seed_booked_rows,version=version+@seed_booked_rows
WHERE train_no='12952' AND journey_date=DATE_ADD(CURDATE(),INTERVAL 1 DAY)
 AND travel_class='AC_3A' AND quota='GN' AND @seed_booked_rows=1 AND available_seats>=1;
COMMIT;

-- Verification: all zero-date counts should be zero.
SELECT 'quota_inventory.updated_at' AS field_name, COUNT(*) AS zero_dates FROM quota_inventory WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%'
UNION ALL SELECT 'seat_allocations.updated_at',COUNT(*) FROM seat_allocations WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%'
UNION ALL SELECT 'train_runs.created_at',COUNT(*) FROM train_runs WHERE CAST(created_at AS CHAR) LIKE '0000-00-00%'
UNION ALL SELECT 'train_runs.updated_at',COUNT(*) FROM train_runs WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%'
UNION ALL SELECT 'waitlist_entries.created_at',COUNT(*) FROM waitlist_entries WHERE CAST(created_at AS CHAR) LIKE '0000-00-00%'
UNION ALL SELECT 'waitlist_entries.updated_at',COUNT(*) FROM waitlist_entries WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%'
UNION ALL SELECT 'processed_events.processed_at',COUNT(*) FROM processed_events WHERE CAST(processed_at AS CHAR) LIKE '0000-00-00%';
SELECT COUNT(*) AS stations_count FROM stations;
SELECT COUNT(*) AS trains_count FROM trains;
SELECT COUNT(*) AS train_runs_count FROM train_runs;
SELECT COUNT(*) AS quota_rows_count FROM quota_inventory;
SELECT COUNT(*) AS seat_rows_count FROM seat_allocations;
SELECT train_no,journey_date,travel_class,quota,total_seats,available_seats,held_seats,booked_seats,updated_at
FROM quota_inventory WHERE train_no='12952' ORDER BY journey_date,travel_class,quota;
