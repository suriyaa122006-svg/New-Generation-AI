package com.newgen.ai.repository;

import com.newgen.ai.entity.AssistantPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AssistantPreferenceRepository extends JpaRepository<AssistantPreference, Long> {
    Optional<AssistantPreference> findTopByOrderByIdAsc();
}
