package com.example.m1dwa.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "pixels",
    uniqueConstraints = {
        @UniqueConstraint(columnNames = {"x", "y"})
    },
    indexes = {
        @Index(name = "idx_pixels_user_id", columnList = "user_id")
    }
)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Pixel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int x;

    @Column(nullable = false)
    private int y;

    @Column(nullable = false)
    private String color;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User lastModifiedBy;

    @Column(nullable = true)
    private LocalDateTime lastModifiedAt;

    @Column(nullable = false)
    private long price = 10;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Biome biome = Biome.PLAINE;

    @Column(name = "is_capital", nullable = false)
    private boolean isCapital = false;

    public Pixel(int x, int y, String color) {
        this.x = x;
        this.y = y;
        this.color = color;
        this.biome = Biome.PLAINE;
        this.isCapital = false;
    }

    public Pixel(int x, int y, String color, Biome biome) {
        this.x = x;
        this.y = y;
        this.color = color;
        this.biome = biome != null ? biome : Biome.PLAINE;
        this.isCapital = false;
    }
}
