package com.example.m1dwa.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.LocalDateTime;

@Entity
@Table(name = "slots", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"user_id", "slot_index"})
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Slot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /*Aide de l'IA pour cette liaison*/
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    @JsonIgnore
    private User user;

    @Column(name = "slot_index", nullable = false)
    private int slotIndex;

    @Column(nullable = false)
    private boolean unlocked = false;

    @Column(nullable = true)
    private String buildingType;

    @Column(nullable = true)
    private LocalDateTime lastBoostAt;

    @Column(nullable = true)
    private LocalDateTime lastAutoBonusAt;

    @Column(nullable = false)
    private boolean parcelPresent = false;

    @Column(nullable = false)
    private boolean broken = false;
}
