package com.library.management.repository;

import com.library.management.entity.LibSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LibSequenceRepository extends JpaRepository<LibSequence, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM LibSequence s WHERE s.seqKey = :seqKey")
    Optional<LibSequence> findForUpdate(@Param("seqKey") String seqKey);
}
