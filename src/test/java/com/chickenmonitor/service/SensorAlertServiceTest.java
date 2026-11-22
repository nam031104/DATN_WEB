package com.chickenmonitor.service;

import com.chickenmonitor.entity.Device;
import com.chickenmonitor.entity.Farm;
import com.chickenmonitor.entity.Sensor;
import com.chickenmonitor.entity.User;
import com.chickenmonitor.repository.NotificationRepository;
import com.chickenmonitor.repository.SensorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class SensorAlertServiceTest {
    private SensorRepository sensors;
    private NotificationRepository notifications;
    private SensorAlertService alertService;
    private Sensor sensor;

    @BeforeEach
    void setUp() {
        sensors = mock(SensorRepository.class);
        notifications = mock(NotificationRepository.class);
        PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        alertService = new SensorAlertService(sensors, notifications, transactions);

        User user = User.builder().userId(1L).build();
        Farm farm = Farm.builder().user(user).name("Chuồng 1").build();
        Device device = Device.builder().farm(farm).name("Thiết bị 1").build();
        sensor = Sensor.builder()
                .sensorId(1L)
                .device(device)
                .typeSensor("Nhiệt độ")
                .thresholdMin(20.0)
                .normalMin(23.0)
                .normalMax(32.0)
                .thresholdMax(35.0)
                .alertState(0)
                .alertCooldownMinutes(120)
                .recoveryCount(0)
                .build();
        when(sensors.findByIdForUpdate(anyLong())).thenReturn(Optional.of(sensor));
        when(sensors.save(any(Sensor.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void alertTypeChangesImmediatelyAndThreeSafeSamplesRecover() {
        alertService.check(sensor, 38.0f, "°C");
        assertEquals(2, sensor.getAlertState());
        assertNotNull(sensor.getLastAlertAt());

        alertService.check(sensor, 19.0f, "°C");
        assertEquals(1, sensor.getAlertState());
        verify(notifications, times(2)).save(any());

        alertService.check(sensor, 25.0f, "°C");
        alertService.check(sensor, 26.0f, "°C");
        assertEquals(2, sensor.getRecoveryCount());
        alertService.check(sensor, 25.0f, "°C");

        assertEquals(0, sensor.getAlertState());
        assertEquals(0, sensor.getRecoveryCount());
        assertNull(sensor.getLastAlertAt());
        verify(notifications, times(2)).save(any());
    }

    @Test
    void sameStateAlertIsRepeatedOnlyAfterConfiguredCooldown() {
        sensor.setAlertState(2);
        sensor.setLastAlertAt(LocalDateTime.now().minusMinutes(119));
        alertService.check(sensor, 38.0f, "°C");
        verify(notifications, never()).save(any());

        sensor.setLastAlertAt(LocalDateTime.now().minusMinutes(121));
        alertService.check(sensor, 38.0f, "°C");
        verify(notifications, times(1)).save(any());
    }

    @Test
    void aSampleOutsideTheSafeRangeResetsRecoveryProgress() {
        sensor.setAlertState(2);
        alertService.check(sensor, 25.0f, "°C");
        assertEquals(1, sensor.getRecoveryCount());

        alertService.check(sensor, 36.0f, "°C");

        assertEquals(0, sensor.getRecoveryCount());
        assertEquals(2, sensor.getAlertState());
    }
}
