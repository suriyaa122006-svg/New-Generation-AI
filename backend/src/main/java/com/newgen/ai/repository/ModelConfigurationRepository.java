package com.newgen.ai.repository;

import com.newgen.ai.entity.ModelConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ModelConfigurationRepository extends JpaRepository<ModelConfiguration, Long> {
    List<ModelConfiguration> findByEnabledTrueOrderByIdAsc();
    Optional<ModelConfiguration> findByProviderAndModelId(String provider, String modelId);
}
