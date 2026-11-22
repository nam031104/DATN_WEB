package com.chickenmonitor.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "sensor")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Sensor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "sensor_id")
    private Long sensorId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false)
    private Device device;

    @Column(name = "external_code", length = 100)
    private String externalCode;

    @Column(name = "type_sensor", nullable = false, length = 50)
    private String typeSensor;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "threshold_min")
    private Double thresholdMin;

    @Column(name = "threshold_max")
    private Double thresholdMax;

    @Column(name = "normal_min")
    private Double normalMin;

    @Column(name = "normal_max")
    private Double normalMax;

    @Column(name = "alert_state", nullable = false)
    @Builder.Default
    private Integer alertState = 0;

    @Column(name = "last_alert_at")
    private LocalDateTime lastAlertAt;

    @Column(name = "alert_cooldown_minutes", nullable = false)
    @Builder.Default
    private Integer alertCooldownMinutes = 120;

    @Column(name = "recovery_count", nullable = false)
    @Builder.Default
    private Integer recoveryCount = 0;

    @OneToMany(mappedBy = "sensor", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SensorData> sensorDataList;

    @PrePersist
    private void defaultNameToType() {
        if (name == null || name.isBlank()) name = typeSensor;
    }
}
