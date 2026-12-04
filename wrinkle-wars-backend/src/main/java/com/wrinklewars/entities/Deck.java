package com.wrinklewars.entities;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Stores a player-owned deck and its game mode.
 */
@org.hibernate.annotations.Check(constraints = "(btrim(name) <> '') AND (version >= 0)")
@Entity
@Table(name = "decks", uniqueConstraints = {@UniqueConstraint(name = "uq_decks_name_user_mode", columnNames = {"user_id", "name", "game_mode_id"})}, indexes = {@Index(name = "idx_decks_user", columnList = "user_id"), @Index(name = "idx_decks_mode", columnList = "game_mode_id")})
public class Deck {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(nullable = false, length = 100)
    private String name;
    @Column(name = "game_mode_id", nullable = false)
    private Integer gameModeId;
    @Version
    @Column(nullable = false)
    private Long version;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected Deck() {}

    public Deck(Integer userId, String name, Integer gameModeId) {
        this.userId = userId;
        this.name = name;
        this.gameModeId = gameModeId;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Integer getUserId() { return userId; }
    public void setUserId(Integer userId) { this.userId = userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getGameModeId() { return gameModeId; }
    public void setGameModeId(Integer gameModeId) { this.gameModeId = gameModeId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_decks_user_id"))
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private UserAccount userReference;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "game_mode_id", referencedColumnName = "id", insertable = false, updatable = false,
       foreignKey = @ForeignKey(name = "fk_decks_game_mode_id"))
    private GameModeConfiguration gameModeReference;

}
