package com.dpdp.consent_orchestrator.repository;

import com.dpdp.consent_orchestrator.entity.ErasureRequest;
import com.dpdp.consent_orchestrator.enums.ErasureStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ErasureRequestRepository extends JpaRepository<ErasureRequest, Long> {

    Optional<ErasureRequest> findTop1ByStatusOrderByRequestedAtAsc(ErasureStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM ErasureRequest e WHERE e.userId = :userId ORDER BY e.requestedAt DESC")
    List<ErasureRequest> findByUserIdForUpdate(@Param("userId") String userId);

    @Modifying
    @Query("""
            UPDATE ErasureRequest e
            SET e.status = :inProgress
            WHERE e.id = :id AND e.status = :pending
            """)
    int claimRequest(
            @Param("id") Long id,
            @Param("inProgress") ErasureStatus inProgress,
            @Param("pending") ErasureStatus pending
    );
}
