package com.bagsgraphics.hmd.people;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ResidentRepository extends JpaRepository<Resident, UUID> {
}
