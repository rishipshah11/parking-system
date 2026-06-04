package com.parking.service.command;

import com.parking.domain.Booking;
import com.parking.domain.ParkingSlot;
import com.parking.dto.BookingRequest;
import com.parking.dto.BookingResponse;
import com.parking.dto.ReleaseResponse;
import com.parking.event.ParkingEventPublisher;
import com.parking.exception.BookingNotFoundException;
import com.parking.exception.NoSlotAvailableException;
import com.parking.exception.SlotLockException;
import com.parking.repository.write.BookingWriteRepository;
import com.parking.repository.write.SlotWriteRepository;
import com.parking.service.PaymentService;
import com.parking.service.PricingService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * =========================================================
 * SYSTEM DESIGN — Command Side (CQRS)
 * =========================================================
 * Handles all writes: allocate, release, cancel.
 *
 * Patterns applied:
 *  ✅ Distributed Lock    — Redisson, prevents race condition on same slot
 *  ✅ Idempotency Keys    — Redis, safe client retries
 *  ✅ Optimistic Locking  — @Version on ParkingSlot
 *  ✅ Cache Eviction      — invalidates read cache after writes
 *  ✅ Circuit Breaker     — Resilience4j on payment call
 *  ✅ Kafka Events        — async notification + analytics
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SlotAllocationService {

    private final SlotWriteRepository    slotWriteRepo;
    private final BookingWriteRepository bookingWriteRepo;
    private final RedissonClient         redissonClient;
    private final StringRedisTemplate    redisTemplate;
    private final PricingService         pricingService;
    private final PaymentService         paymentService;
    private final ParkingEventPublisher  eventPublisher;

    private static final String LOCK_PREFIX = "parking:lock:slot:";
    private static final String IDEM_PREFIX = "parking:idempotency:";
    private static final long   LOCK_WAIT   = 5;    // seconds to wait for lock
    private static final long   LOCK_LEASE  = 30;   // max seconds lock held
    private static final long   IDEM_TTL    = 24;   // idempotency key TTL (hours)

    // ─────────────────────────────────────────────────────────
    // ALLOCATE SLOT
    // ─────────────────────────────────────────────────────────

    @Transactional
    @CacheEvict(value = {"slotAvailability", "floorSummary", "slotCount"}, allEntries = true)
    public BookingResponse allocateSlot(BookingRequest request) {

        // Step 1 — Idempotency check
        // If client retries (network timeout), same response returned.
        // No duplicate booking created.
        String idemKey     = IDEM_PREFIX + request.getIdempotencyKey();
        String cachedResult = redisTemplate.opsForValue().get(idemKey);
        if (cachedResult != null) {
            log.info("Idempotent request — returning cached response: key={}",
                    request.getIdempotencyKey());
            return BookingResponse.fromJson(cachedResult);
        }

        // Step 2 — Find candidate slot from write DB
        // Uses index: idx_slot_floor_vehicle for fast lookup
        ParkingSlot slot = slotWriteRepo
                .findFirstAvailableSlot(request.getFloorNumber(), request.getVehicleType())
                .orElseThrow(() -> {
                    eventPublisher.publishLotFullAlert(
                            request.getFloorNumber(), request.getVehicleType().name());
                    return new NoSlotAvailableException(
                            "No " + request.getVehicleType()
                            + " slot available on floor " + request.getFloorNumber());
                });

        // Step 3 — Acquire distributed lock on this specific slot
        //
        // WHY: Two concurrent requests both read the same slot as AVAILABLE.
        // Without lock → both save it as OCCUPIED → double booking.
        // With Redisson lock → only one thread proceeds; other fails fast.
        // Redisson uses Redis SET NX PX internally (atomic operation).
        String lockKey = LOCK_PREFIX + slot.getId();
        RLock  lock    = redissonClient.getLock(lockKey);

        try {
            boolean acquired = lock.tryLock(LOCK_WAIT, LOCK_LEASE, TimeUnit.SECONDS);
            if (!acquired) {
                throw new SlotLockException(
                        "Slot " + slot.getSlotCode() + " is being processed. Please retry.");
            }

            // Step 4 — Re-validate inside lock (TOCTOU prevention)
            // Slot status might have changed between Step 2 and Step 3.
            slot = slotWriteRepo.findById(slot.getId())
                    .filter(s -> s.getStatus() == ParkingSlot.SlotStatus.AVAILABLE)
                    .orElseThrow(() -> new NoSlotAvailableException(
                            "Slot just became unavailable. Please retry."));

            // Step 5 — Create booking
            BigDecimal ratePerHour = pricingService.getRatePerHour(request.getVehicleType());
            LocalDateTime entryTime = request.getEntryTime() != null
                    ? request.getEntryTime() : LocalDateTime.now();

            Booking booking = Booking.builder()
                    .id(UUID.randomUUID().toString())
                    .slot(slot)
                    .vehicleNumber(request.getVehicleNumber())
                    .vehicleType(request.getVehicleType())
                    .entryTime(entryTime)
                    .status(Booking.BookingStatus.ACTIVE)
                    .paymentStatus(Booking.PaymentStatus.PENDING)
                    .build();

            // Step 6 — Atomic DB update
            // @Version on ParkingSlot: if another thread sneaked through,
            // Hibernate throws OptimisticLockException here.
            slot.setStatus(ParkingSlot.SlotStatus.OCCUPIED);
            slotWriteRepo.save(slot);
            bookingWriteRepo.save(booking);

            // Step 7 — Build response
            BookingResponse response = BookingResponse.builder()
                    .bookingId(booking.getId())
                    .slotCode(slot.getSlotCode())
                    .floorNumber(slot.getFloorNumber())
                    .vehicleNumber(request.getVehicleNumber())
                    .vehicleType(request.getVehicleType())
                    .entryTime(entryTime)
                    .ratePerHour(ratePerHour)
                    .status("ACTIVE")
                    .message("Slot allocated successfully")
                    .build();

            // Step 8 — Store idempotency result (24h TTL)
            redisTemplate.opsForValue().set(
                    idemKey, response.toJson(), Duration.ofHours(IDEM_TTL));

            // Step 9 — Publish Kafka event (async, non-blocking)
            // Notification + analytics happen outside the transaction.
            // Booking is already saved even if Kafka is temporarily down.
            eventPublisher.publishSlotBooked(
                    booking.getId(), slot.getSlotCode(), slot.getFloorNumber(),
                    request.getVehicleNumber(), request.getVehicleType(), entryTime);

            log.info("Slot allocated — slotCode={} vehicle={} bookingId={}",
                    slot.getSlotCode(), request.getVehicleNumber(), booking.getId());

            return response;

        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    // ─────────────────────────────────────────────────────────
    // RELEASE SLOT
    // ─────────────────────────────────────────────────────────

    @Transactional
    @CacheEvict(value = {"slotAvailability", "floorSummary", "slotCount"}, allEntries = true)
    @CircuitBreaker(name = "paymentService", fallbackMethod = "releaseWithoutPayment")
    public ReleaseResponse releaseSlot(String bookingId) {

        Booking booking = bookingWriteRepo.findActiveBookingById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));

        pricingService.computeFinalPrice(booking);

        // This call is guarded by Circuit Breaker.
        // If it fails repeatedly, releaseWithoutPayment() is called instead.
        String txnId = paymentService.charge(
                bookingId, booking.getTotalAmount(), booking.getVehicleNumber());

        booking.setStatus(Booking.BookingStatus.COMPLETED);
        booking.setPaymentStatus(Booking.PaymentStatus.COMPLETED);
        booking.getSlot().setStatus(ParkingSlot.SlotStatus.AVAILABLE);
        bookingWriteRepo.save(booking);

        eventPublisher.publishSlotReleased(
                bookingId, booking.getSlot().getSlotCode(),
                booking.getSlot().getFloorNumber(), booking.getVehicleNumber(),
                booking.getTotalAmount(), "COMPLETED");

        log.info("Slot released — bookingId={} amount={} txnId={}",
                bookingId, booking.getTotalAmount(), txnId);

        return ReleaseResponse.builder()
                .bookingId(bookingId)
                .slotCode(booking.getSlot().getSlotCode())
                .vehicleNumber(booking.getVehicleNumber())
                .entryTime(booking.getEntryTime())
                .exitTime(booking.getExitTime())
                .hoursParked(booking.getHoursParked())
                .baseAmount(booking.getBaseAmount())
                .taxAmount(booking.getTaxAmount())
                .totalAmount(booking.getTotalAmount())
                .paymentStatus("COMPLETED")
                .status("COMPLETED")
                .message("Vehicle exited. Charged: ₹" + booking.getTotalAmount())
                .build();
    }

    /**
     * Circuit Breaker fallback — payment service is down.
     * Releases the slot anyway (car must leave!) and queues
     * payment retry via Kafka.
     */
    @Transactional
    @CacheEvict(value = {"slotAvailability", "floorSummary", "slotCount"}, allEntries = true)
    public ReleaseResponse releaseWithoutPayment(String bookingId, Exception ex) {
        log.warn("Payment unavailable ({}). Releasing slot, queuing retry: {}",
                ex.getMessage(), bookingId);

        Booking booking = bookingWriteRepo.findActiveBookingById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));

        pricingService.computeFinalPrice(booking);
        booking.setStatus(Booking.BookingStatus.COMPLETED);
        booking.setPaymentStatus(Booking.PaymentStatus.RETRY_QUEUED);
        booking.getSlot().setStatus(ParkingSlot.SlotStatus.AVAILABLE);
        bookingWriteRepo.save(booking);

        eventPublisher.publishPaymentRetry(bookingId);
        eventPublisher.publishSlotReleased(
                bookingId, booking.getSlot().getSlotCode(),
                booking.getSlot().getFloorNumber(), booking.getVehicleNumber(),
                booking.getTotalAmount(), "RETRY_QUEUED");

        return ReleaseResponse.builder()
                .bookingId(bookingId)
                .slotCode(booking.getSlot().getSlotCode())
                .vehicleNumber(booking.getVehicleNumber())
                .entryTime(booking.getEntryTime())
                .exitTime(booking.getExitTime())
                .hoursParked(booking.getHoursParked())
                .totalAmount(booking.getTotalAmount())
                .paymentStatus("RETRY_QUEUED")
                .status("COMPLETED")
                .message("Slot released. Payment will be collected shortly.")
                .build();
    }

    // ─────────────────────────────────────────────────────────
    // CANCEL BOOKING
    // ─────────────────────────────────────────────────────────

    @Transactional
    @CacheEvict(value = {"slotAvailability", "floorSummary", "slotCount"}, allEntries = true)
    public void cancelBooking(String bookingId) {
        Booking booking = bookingWriteRepo.findActiveBookingById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));

        booking.setStatus(Booking.BookingStatus.CANCELLED);
        booking.getSlot().setStatus(ParkingSlot.SlotStatus.AVAILABLE);
        bookingWriteRepo.save(booking);

        log.info("Booking cancelled — bookingId={}", bookingId);
    }
}
