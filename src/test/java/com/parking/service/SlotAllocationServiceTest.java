package com.parking.service;

import com.parking.domain.Booking;
import com.parking.domain.ParkingSlot;
import com.parking.dto.BookingRequest;
import com.parking.dto.BookingResponse;
import com.parking.event.ParkingEventPublisher;
import com.parking.exception.NoSlotAvailableException;
import com.parking.exception.SlotLockException;
import com.parking.repository.write.BookingWriteRepository;
import com.parking.repository.write.SlotWriteRepository;
import com.parking.service.command.SlotAllocationService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SlotAllocationServiceTest {

    @Mock SlotWriteRepository    slotWriteRepo;
    @Mock BookingWriteRepository bookingWriteRepo;
    @Mock RedissonClient         redissonClient;
    @Mock RLock                  rLock;
    @Mock StringRedisTemplate    redisTemplate;
    @Mock ValueOperations<String, String> valueOps;
    @Mock PricingService         pricingService;
    @Mock PaymentService         paymentService;
    @Mock ParkingEventPublisher  eventPublisher;

    @InjectMocks
    SlotAllocationService service;

    private ParkingSlot availableSlot;
    private BookingRequest request;

    @BeforeEach
    void setUp() throws InterruptedException {
        availableSlot = ParkingSlot.builder()
                .id(1L)
                .slotCode("F1-FW-01")
                .floorNumber(1)
                .vehicleType(ParkingSlot.VehicleType.FOUR_WHEELER)
                .status(ParkingSlot.SlotStatus.AVAILABLE)
                .version(0L)
                .build();

        request = BookingRequest.builder()
                .floorNumber(1)
                .vehicleType(ParkingSlot.VehicleType.FOUR_WHEELER)
                .vehicleNumber("MH12AB1234")
                .idempotencyKey("test-idem-key-001")
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(redissonClient.getLock(anyString())).thenReturn(rLock);
        when(rLock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(rLock.isHeldByCurrentThread()).thenReturn(true);
        when(pricingService.getRatePerHour(any())).thenReturn(new BigDecimal("50"));
    }

    @Test
    @DisplayName("Should allocate slot successfully")
    void allocateSlot_success() {
        // Arrange
        when(valueOps.get(anyString())).thenReturn(null);  // no cached response
        when(slotWriteRepo.findFirstAvailableSlot(1, ParkingSlot.VehicleType.FOUR_WHEELER))
                .thenReturn(Optional.of(availableSlot));
        when(slotWriteRepo.findById(1L)).thenReturn(Optional.of(availableSlot));
        when(bookingWriteRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(slotWriteRepo.save(any())).thenReturn(availableSlot);

        // Act
        BookingResponse response = service.allocateSlot(request);

        // Assert
        assertThat(response).isNotNull();
        assertThat(response.getSlotCode()).isEqualTo("F1-FW-01");
        assertThat(response.getVehicleNumber()).isEqualTo("MH12AB1234");
        assertThat(response.getStatus()).isEqualTo("ACTIVE");

        verify(slotWriteRepo).save(argThat(s -> s.getStatus() == ParkingSlot.SlotStatus.OCCUPIED));
        verify(bookingWriteRepo).save(any(Booking.class));
        verify(eventPublisher).publishSlotBooked(any(), any(), any(), any(), any(), any());
        verify(valueOps).set(anyString(), anyString(), any());
    }

    @Test
    @DisplayName("Should return cached response on duplicate idempotency key")
    void allocateSlot_idempotentRequest() {
        // Arrange — cached response exists
        BookingResponse cached = BookingResponse.builder()
                .bookingId("existing-booking-id")
                .slotCode("F1-FW-01")
                .status("ACTIVE")
                .build();
        when(valueOps.get(anyString())).thenReturn(cached.toJson());

        // Act
        BookingResponse response = service.allocateSlot(request);

        // Assert — DB and Kafka should NOT be called
        assertThat(response.getBookingId()).isEqualTo("existing-booking-id");
        verifyNoInteractions(slotWriteRepo, bookingWriteRepo, eventPublisher);
    }

    @Test
    @DisplayName("Should throw NoSlotAvailableException when no slot found")
    void allocateSlot_noSlotAvailable() {
        when(valueOps.get(anyString())).thenReturn(null);
        when(slotWriteRepo.findFirstAvailableSlot(any(), any()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.allocateSlot(request))
                .isInstanceOf(NoSlotAvailableException.class)
                .hasMessageContaining("No FOUR_WHEELER slot available on floor 1");
    }

    @Test
    @DisplayName("Should throw SlotLockException when lock cannot be acquired")
    void allocateSlot_lockNotAcquired() throws InterruptedException {
        when(valueOps.get(anyString())).thenReturn(null);
        when(slotWriteRepo.findFirstAvailableSlot(any(), any()))
                .thenReturn(Optional.of(availableSlot));
        when(rLock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenReturn(false);

        assertThatThrownBy(() -> service.allocateSlot(request))
                .isInstanceOf(SlotLockException.class);
    }

    @Test
    @DisplayName("Should always release lock even on exception")
    void allocateSlot_releasesLockOnException() throws InterruptedException {
        when(valueOps.get(anyString())).thenReturn(null);
        when(slotWriteRepo.findFirstAvailableSlot(any(), any()))
                .thenReturn(Optional.of(availableSlot));
        when(slotWriteRepo.findById(1L)).thenThrow(new RuntimeException("DB error"));

        assertThatThrownBy(() -> service.allocateSlot(request))
                .isInstanceOf(RuntimeException.class);

        verify(rLock).unlock();  // Lock must be released
    }
}
