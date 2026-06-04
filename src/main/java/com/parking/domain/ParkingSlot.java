package com.parking.domain;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "parking_slots", indexes = {
    @Index(name = "idx_slot_floor_status",  columnList = "floor_number, status"),
    @Index(name = "idx_slot_vehicle_type",  columnList = "vehicle_type, status"),
    @Index(name = "idx_slot_floor_vehicle", columnList = "floor_number, vehicle_type, status")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ParkingSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "floor_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Floor floor;

    @Column(name = "floor_number", nullable = false)
    private Integer floorNumber;

    @Column(name = "slot_code", nullable = false, unique = true, length = 20)
    private String slotCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 20)
    private VehicleType vehicleType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SlotStatus status;

    // Optimistic Locking — prevents stale concurrent DB writes
    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public enum SlotStatus {
        AVAILABLE, OCCUPIED, RESERVED, MAINTENANCE
    }

    public enum VehicleType {
        TWO_WHEELER, FOUR_WHEELER, EV
    }
}
