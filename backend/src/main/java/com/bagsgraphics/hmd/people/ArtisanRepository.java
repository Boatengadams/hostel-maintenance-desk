package com.bagsgraphics.hmd.people;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ArtisanRepository extends JpaRepository<Artisan, UUID> {

    @Query("select distinct a from Artisan a join a.categories c where a.active = true and c.id = :categoryId")
    List<Artisan> findActiveSkilledIn(@Param("categoryId") UUID categoryId);

    List<Artisan> findByActiveTrue();
}
