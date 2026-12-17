package com.bagsgraphics.hmd.people;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.campus.Room;

/** A student's hostel profile. One per user. Tickets copy the room at report time, so moving rooms keeps history right. */
@Entity
@Table(name = "residents")
public class Resident {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "room_id")
    private Room room;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(nullable = false)
    private Instant noticeAcceptedAt;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Resident() {}

    public Resident(UUID userId, Room room, String phone) {
        this.userId = userId;
        this.room = room;
        this.phone = phone;
        this.noticeAcceptedAt = Instant.now();
    }

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void moveTo(Room room, String phone) {
        this.room = room;
        this.phone = phone;
    }

    public UUID getUserId() { return userId; }
    public Room getRoom() { return room; }
    public String getPhone() { return phone; }
    public Instant getNoticeAcceptedAt() { return noticeAcceptedAt; }
}
