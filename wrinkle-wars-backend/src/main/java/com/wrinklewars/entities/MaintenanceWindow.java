package com.wrinklewars.entities;
import jakarta.persistence.*;
import java.time.Instant;
/**
 * Stores the single scheduled maintenance interval and its player-facing message.
 */
@Entity @Table(name="maintenance_window")
public class MaintenanceWindow {
    /** The service addresses one persistent window with a fixed identifier. */
    @Id private Integer id=1;
    @Column(nullable=false) private Instant startsAt;
    @Column(nullable=false) private Instant endsAt;
    @Column(nullable=false,length=500) private String message;
    protected MaintenanceWindow() {}
    public MaintenanceWindow(Instant startsAt,Instant endsAt,String message){this.startsAt=startsAt;this.endsAt=endsAt;this.message=message;}
    public Instant getStartsAt(){return startsAt;}
    public Instant getEndsAt(){return endsAt;}
    public String getMessage(){return message;}
    public void change(Instant startsAt,Instant endsAt,String message){this.startsAt=startsAt;this.endsAt=endsAt;this.message=message;}
}
