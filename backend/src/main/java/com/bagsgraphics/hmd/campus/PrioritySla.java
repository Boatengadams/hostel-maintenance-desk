package com.bagsgraphics.hmd.campus;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** R4: how long a ticket of this priority may wait before it is overdue, plus fallback keywords for this priority. */
@Entity
@Table(name = "priority_sla")
public class PrioritySla {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Priority priority;

    @Column(nullable = false)
    private int hours;

    @Column(nullable = false, columnDefinition = "text")
    private String keywords = "";

    protected PrioritySla() {}

    public void update(int hours, List<String> keywords) {
        this.hours = hours;
        this.keywords = String.join(",", keywords.stream()
                .map(k -> k.strip().toLowerCase(Locale.ROOT)).filter(k -> !k.isEmpty()).distinct().toList());
    }

    public List<String> keywordList() {
        return keywords.isBlank() ? List.of() : Arrays.stream(keywords.split(",")).map(String::strip).toList();
    }

    public Priority getPriority() { return priority; }
    public int getHours() { return hours; }
}
