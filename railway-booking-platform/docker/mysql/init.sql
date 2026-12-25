-- Auto-initialized by MySQL container on first startup
-- Creates one database and dedicated user per microservice (Database-per-Service pattern)

CREATE DATABASE IF NOT EXISTS authdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS userdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS inventorydb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS bookingdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS paymentdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'auth'@'%' IDENTIFIED BY 'auth';
GRANT ALL PRIVILEGES ON authdb.* TO 'auth'@'%';

CREATE USER IF NOT EXISTS 'user'@'%' IDENTIFIED BY 'user';
GRANT ALL PRIVILEGES ON userdb.* TO 'user'@'%';

CREATE USER IF NOT EXISTS 'inventory'@'%' IDENTIFIED BY 'inventory';
GRANT ALL PRIVILEGES ON inventorydb.* TO 'inventory'@'%';

CREATE USER IF NOT EXISTS 'booking'@'%' IDENTIFIED BY 'booking';
GRANT ALL PRIVILEGES ON bookingdb.* TO 'booking'@'%';

CREATE USER IF NOT EXISTS 'payment'@'%' IDENTIFIED BY 'payment';
GRANT ALL PRIVILEGES ON paymentdb.* TO 'payment'@'%';

FLUSH PRIVILEGES;