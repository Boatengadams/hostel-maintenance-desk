package com.bagsgraphics.hmd.people;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import com.bagsgraphics.hmd.campus.Category;

/** A tradesperson. Rule: at least one trade; inactive artisans are never suggested or bookable. */
@Entity
@Table(name = "artisans")
public class Artisan {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "artisan_categories",
            joinColumns = @JoinColumn(name = "artisan_id"),
            inverseJoinColumns = @JoinColumn(name = "category_id"))
    private Set<Category> categories = new HashSet<>();

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Artisan() {}

    public Artisan(UUID userId, String phone, Set<Category> categories) {
        this.userId = userId;
        update(phone, categories, true);
    }

    @PrePersist
    void onCreate() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void update(String phone, Set<Category> categories, boolean active) {
        if (categories.isEmpty()) {
            throw new IllegalArgumentException("An artisan needs at least one trade");
        }
        this.phone = phone;
        this.categories.clear();
        this.categories.addAll(categories);
        this.active = active;
    }

    public boolean isSkilledIn(UUID categoryId) {
        return categories.stream().anyMatch(c -> c.getId().equals(categoryId));
    }

    public UUID getUserId() { return userId; }
    public String getPhone() { return phone; }
    public boolean isActive() { return active; }
    public Set<Category> getCategories() { return categories; }
}
