package com.safesense.repository;

import com.safesense.model.ImpactMeasurement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ImpactMeasurementRepository extends JpaRepository<ImpactMeasurement, Long> {

    List<ImpactMeasurement> findAllByOrderByMeasuredAtDesc();
}
