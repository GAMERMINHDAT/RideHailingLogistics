package com.ridehailing.ridehailinglogistics.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "drivers")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Driver {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "phone", nullable = false, unique = true, length = 20)
    private String phone;

    @Column(name = "license_plate", length = 20)
    private String licensePlate;

    @Column(name = "vehicle_model", length = 100)
    private String vehicleModel;

    @Builder.Default
    @Column(name = "status", nullable = false, length = 20)
    private String status = "OFFLINE";

    @Column(name = "current_lat")
    private Double currentLat;

    @Column(name = "current_lng")
    private Double currentLng;
}