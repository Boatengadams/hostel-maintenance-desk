package com.bagsgraphics.hmd.campus;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.common.BaseEntity;

/** A trade, e.g. Plumbing. Keywords feed the fallback classifier (FR4). Deactivate instead of deleting. */
@Entity
@Table(name = "categories")
public class Category extends BaseEntity {

    @Column(nullable = false, unique = true, length = 60)
    private String name;

    /** Comma-separated, lower case. */
    @Column(nullable = false, columnDefinition = "text")
    private String keywords = "";

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 100;

    protected Category() {}

    public Category(String name, List<String> keywords, int sortOrder) {
        update(name, keywords, true, sortOrder);
    }

    public void update(String name, List<String> keywords, boolean active, int sortOrder) {
        this.name = name.strip();
        this.keywords = String.join(",", keywords.stream()
                .map(k -> k.strip().toLowerCase(Locale.ROOT)).filter(k -> !k.isEmpty()).distinct().toList());
        this.active = active;
        this.sortOrder = sortOrder;
    }

    public List<String> keywordList() {
        return keywords.isBlank() ? List.of() : Arrays.stream(keywords.split(",")).map(String::strip).toList();
    }

    public String getName() { return name; }
    public boolean isActive() { return active; }
    public int getSortOrder() { return sortOrder; }
}
