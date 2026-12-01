package com.example.m1dwa.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name = "brush", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"user_id", "brush_upgrade"})
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Brush {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    @JsonIgnore
    private User user;

    @Column(name = "brush_upgrade", nullable = false, length = 20)
    private String brushUpgrade;

    public Brush(User user, String brushUpgrade) {
        this.user = user;
        this.brushUpgrade = brushUpgrade;
    }
}
