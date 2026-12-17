package com.bagsgraphics.hmd.ai;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AiSuggestionRepository extends JpaRepository<AiSuggestion, UUID> {
}
