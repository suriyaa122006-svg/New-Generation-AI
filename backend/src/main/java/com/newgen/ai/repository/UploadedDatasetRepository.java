package com.newgen.ai.repository;

import com.newgen.ai.entity.UploadedDataset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UploadedDatasetRepository extends JpaRepository<UploadedDataset, Long> {
    List<UploadedDataset> findTop20ByOrderByCreatedAtDesc();
}
