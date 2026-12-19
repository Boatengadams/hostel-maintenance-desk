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

    /** The hall's own colours as #rrggbb (optional). The frontend derives readable shades from them. */
    @Column(name = "color_primary", length = 7)
    private String colorPrimary;

    @Column(name = "color_secondary", length = 7)
    private String colorSecondary;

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

    public void setColours(String primary, String secondary) {
        this.colorPrimary = normalise(primary);
        this.colorSecondary = this.colorPrimary == null ? null : normalise(secondary);
    }

    private static String normalise(String c) {
        return c == null || c.isBlank() ? null : c.strip().toLowerCase(java.util.Locale.ROOT);
    }

    public String getName() { return name; }
    public String getColorPrimary() { return colorPrimary; }
    public String getColorSecondary() { return colorSecondary; }
    public String getArea() { return area; }
    public boolean isActive() { return active; }
}
