package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;


/**
 * Defines a reference category for consumable cards.
 */
@org.hibernate.annotations.Check(constraints = "(btrim(name) <> '')")
@Entity
@Table(name = "consumable_categories")
public class ConsumableCategory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 60, unique = true)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    public ConsumableCategory() {}

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
