package com.bagsgraphics.hmd.campus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.common.BaseEntity;

@Entity
@Table(name = "hostels")
public class Hostel extends BaseEntity {

    @Column(nullable = false, unique = true, length = 80)
    private String name;

    @Column(length = 120)
    private String area;

    @Column(nullable = false)
    private boolean active = true;

    protected Hostel() {}

    public Hostel(String name, String area) {
        this.name = name.strip();
        this.area = area == null ? null : area.strip();
    }

    public void update(String name, String area, boolean active) {
        this.name = name.strip();
        this.area = area == null ? null : area.strip();
        this.active = active;
    }

    public String getName() { return name; }
    public String getArea() { return area; }
    public boolean isActive() { return active; }
}
