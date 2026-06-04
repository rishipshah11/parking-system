-- V1__init.sql  (MySQL)

CREATE TABLE floors (
    id           INT          NOT NULL AUTO_INCREMENT PRIMARY KEY,
    floor_number INT          NOT NULL UNIQUE,
    total_slots  INT          NOT NULL,
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE parking_slots (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    floor_id     BIGINT       NOT NULL,
    floor_number INT          NOT NULL,
    slot_code    VARCHAR(20)  NOT NULL UNIQUE,
    vehicle_type VARCHAR(20)  NOT NULL,
    status       VARCHAR(20)  NOT NULL DEFAULT 'AVAILABLE',
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_slot_floor FOREIGN KEY (floor_id) REFERENCES floors(id),
    INDEX idx_slot_floor_status  (floor_number, status),
    INDEX idx_slot_vehicle_type  (vehicle_type, status),
    INDEX idx_slot_floor_vehicle (floor_number, vehicle_type, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE bookings (
    id             VARCHAR(36)   NOT NULL PRIMARY KEY,
    slot_id        BIGINT        NOT NULL,
    vehicle_number VARCHAR(20)   NOT NULL,
    vehicle_type   VARCHAR(20)   NOT NULL,
    entry_time     DATETIME      NOT NULL,
    exit_time      DATETIME,
    hours_parked   DECIMAL(5,2),
    base_amount    DECIMAL(10,2),
    tax_amount     DECIMAL(10,2),
    total_amount   DECIMAL(10,2),
    status         VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    payment_status VARCHAR(20)   DEFAULT 'PENDING',
    created_at     DATETIME      DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_booking_slot FOREIGN KEY (slot_id) REFERENCES parking_slots(id),
    INDEX idx_booking_vehicle (vehicle_number),
    INDEX idx_booking_status  (status),
    INDEX idx_booking_slot    (slot_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Seed floors
INSERT INTO floors (floor_number, total_slots) VALUES (1,10),(2,10),(3,10);

-- Floor 1
INSERT INTO parking_slots (floor_id, floor_number, slot_code, vehicle_type) VALUES
(1,1,'F1-TW-01','TWO_WHEELER'),(1,1,'F1-TW-02','TWO_WHEELER'),
(1,1,'F1-TW-03','TWO_WHEELER'),(1,1,'F1-TW-04','TWO_WHEELER'),
(1,1,'F1-FW-01','FOUR_WHEELER'),(1,1,'F1-FW-02','FOUR_WHEELER'),
(1,1,'F1-FW-03','FOUR_WHEELER'),(1,1,'F1-FW-04','FOUR_WHEELER'),
(1,1,'F1-EV-01','EV'),(1,1,'F1-EV-02','EV');

-- Floor 2
INSERT INTO parking_slots (floor_id, floor_number, slot_code, vehicle_type) VALUES
(2,2,'F2-TW-01','TWO_WHEELER'),(2,2,'F2-TW-02','TWO_WHEELER'),
(2,2,'F2-TW-03','TWO_WHEELER'),(2,2,'F2-TW-04','TWO_WHEELER'),
(2,2,'F2-FW-01','FOUR_WHEELER'),(2,2,'F2-FW-02','FOUR_WHEELER'),
(2,2,'F2-FW-03','FOUR_WHEELER'),(2,2,'F2-FW-04','FOUR_WHEELER'),
(2,2,'F2-EV-01','EV'),(2,2,'F2-EV-02','EV');

-- Floor 3
INSERT INTO parking_slots (floor_id, floor_number, slot_code, vehicle_type) VALUES
(3,3,'F3-TW-01','TWO_WHEELER'),(3,3,'F3-TW-02','TWO_WHEELER'),
(3,3,'F3-TW-03','TWO_WHEELER'),(3,3,'F3-TW-04','TWO_WHEELER'),
(3,3,'F3-FW-01','FOUR_WHEELER'),(3,3,'F3-FW-02','FOUR_WHEELER'),
(3,3,'F3-FW-03','FOUR_WHEELER'),(3,3,'F3-FW-04','FOUR_WHEELER'),
(3,3,'F3-EV-01','EV'),(3,3,'F3-EV-02','EV');
