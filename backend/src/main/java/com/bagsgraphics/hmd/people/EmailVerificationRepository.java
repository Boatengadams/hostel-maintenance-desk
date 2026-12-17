package com.bagsgraphics.hmd.people;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, UUID> {

    Optional<EmailVerification> findByTokenHash(String tokenHash);

    /** Expires old links (used_at stays empty, so "was this account ever verified?" stays answerable). */
    @Modifying
    @Query("update EmailVerification v set v.expiresAt = :now where v.userId = :userId and v.usedAt is null and v.expiresAt > :now")
    int expireAllForUser(@Param("userId") UUID userId, @Param("now") Instant now);

    boolean existsByUserId(UUID userId);

    boolean existsByUserIdAndUsedAtIsNotNull(UUID userId);
}
