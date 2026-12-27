package com.library.management.repository;

import com.library.management.entity.LibFeePlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LibFeePlanRepository extends JpaRepository<LibFeePlan, Long> {
    Optional<LibFeePlan> findByCodeIgnoreCase(String code);
    List<LibFeePlan> findByActiveTrueOrderByFeeTypeAscCodeAsc();
    List<LibFeePlan> findByFeeTypeAndActiveTrueAndBlocksCirculationTrue(String feeType);
}
