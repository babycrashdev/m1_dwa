package com.example.m1dwa.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "structures")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Structure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private User owner;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id", unique = true, nullable = true)
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private Slot slot;

    @Column(name = "building_type", nullable = false, length = 30)
    private String buildingType;

    @Column(nullable = false)
    private int x;

    @Column(nullable = false)
    private int y;

    @Column(nullable = false)
    private int size;

    @Column(nullable = false)
    private int hp;

    @Column(name = "max_hp", nullable = false)
    private int maxHp;

    @Column(name = "last_tick_at")
    private LocalDateTime lastTickAt;

    @Column(name = "regen_toggle", nullable = false)
    private boolean regenToggle = false;
}
