package com.bagsgraphics.hmd.fault;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.campus.Priority;
import com.bagsgraphics.hmd.common.BaseEntity;

/**
 * One entry in the fault catalogue, e.g. "Toilet blocked or overflowing" → Plumbing, High.
 * Picking it sets the ticket's trade and usual urgency; extra words and photos can only raise the urgency.
 */
@Entity
@Table(name = "fault_types")
public class FaultType extends BaseEntity {

    @Column(nullable = false, unique = true, length = 80)
    private String name;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_priority", nullable = false, length = 10)
    private Priority defaultPriority;

    /** Comma-separated, lower case: everyday words students type ("no current", "choked"). */
    @Column(nullable = false, length = 500)
    private String keywords = "";

    @Column(nullable = false, length = 30)
    private String icon = "tool";

    @Column(name = "photo_file_id")
    private UUID photoFileId;

    /** A built-in picture shipped with the web app, e.g. /img/faults/blocked-toilet.webp. */
    @Column(name = "photo_path", length = 200)
    private String photoPath;

    /** Who made the picture and its licence (free-licence sources only). */
    @Column(name = "photo_credit", length = 300)
    private String photoCredit;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 100;

    @Column(nullable = false)
    private boolean active = true;

    protected FaultType() {}

    public FaultType(String name, UUID categoryId, Priority defaultPriority) {
        this.name = name.strip();
        this.categoryId = categoryId;
        this.defaultPriority = defaultPriority;
    }

    public void update(String name, UUID categoryId, Priority defaultPriority, List<String> keywords, String icon,
                       String photoCredit, int sortOrder, boolean active) {
        this.name = name.strip();
        this.categoryId = categoryId;
        this.defaultPriority = defaultPriority;
        this.keywords = String.join(",", keywords.stream().map(k -> k.strip().toLowerCase(Locale.ROOT))
                .filter(k -> !k.isEmpty()).distinct().toList());
        this.icon = icon == null || icon.isBlank() ? "tool" : icon.strip();
        this.photoCredit = photoCredit == null || photoCredit.isBlank() ? null : photoCredit.strip();
        this.sortOrder = sortOrder;
        this.active = active;
    }

    void usePhoto(UUID fileId) {
        this.photoFileId = fileId;
    }

    public String getName() { return name; }
    public UUID getCategoryId() { return categoryId; }
    public Priority getDefaultPriority() { return defaultPriority; }
    public List<String> keywordList() {
        return keywords.isBlank() ? List.of() : Arrays.stream(keywords.split(",")).map(String::strip).filter(k -> !k.isEmpty()).toList();
    }
    public String getIcon() { return icon; }
    public UUID getPhotoFileId() { return photoFileId; }
    public String getPhotoPath() { return photoPath; }
    public String getPhotoCredit() { return photoCredit; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
}
