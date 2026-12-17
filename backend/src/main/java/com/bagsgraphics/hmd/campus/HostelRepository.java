package com.bagsgraphics.hmd.campus;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HostelRepository extends JpaRepository<Hostel, UUID> {
    List<Hostel> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);
}
