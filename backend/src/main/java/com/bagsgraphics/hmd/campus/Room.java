package com.bagsgraphics.hmd.campus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.common.BaseEntity;

/** A room belongs to one hostel; (hostel, block, room number) is unique. */
@Entity
@Table(name = "rooms")
public class Room extends BaseEntity {

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "hostel_id")
    private Hostel hostel;

    @Column(nullable = false, length = 20)
    private String block;

    @Column(name = "room_no", nullable = false, length = 20)
    private String roomNo;

    @Column(nullable = false)
    private int capacity = 1;

    @Column(nullable = false)
    private boolean active = true;

    protected Room() {}

    public Room(Hostel hostel, String block, String roomNo, int capacity) {
        this.hostel = hostel;
        this.block = block.strip().toUpperCase(java.util.Locale.ROOT);
        this.roomNo = roomNo.strip().toUpperCase(java.util.Locale.ROOT);
        this.capacity = capacity;
    }

    public void update(int capacity, boolean active) {
        this.capacity = capacity;
        this.active = active;
    }

    /** e.g. "Asante Hall, Block A, Room A07" */
    public String label() {
        return hostel.getName() + ", Block " + block + ", Room " + roomNo;
    }

    public Hostel getHostel() { return hostel; }
    public String getBlock() { return block; }
    public String getRoomNo() { return roomNo; }
    public int getCapacity() { return capacity; }
    public boolean isActive() { return active; }
}
