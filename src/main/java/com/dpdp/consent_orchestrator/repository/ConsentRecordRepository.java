package com.dpdp.consent_orchestrator.repository;

import com.dpdp.consent_orchestrator.entity.ConsentRecord;
import com.dpdp.consent_orchestrator.enums.ConsentPurpose;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConsentRecordRepository extends JpaRepository<ConsentRecord, Long> {

    List<ConsentRecord> findByUserIdOrderByCreatedAtAscIdAsc(String userId);

    Optional<ConsentRecord> findTopByUserIdAndPurposeOrderByCreatedAtDescIdDesc(
            String userId,
            ConsentPurpose purpose
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ConsentRecord> findTopByUserIdOrderByCreatedAtDescIdDesc(String userId);

    @Query("""
            SELECT DISTINCT c.userId FROM ConsentRecord c
            WHERE (c.previousHash IS NULL OR c.previousHash = '')
              AND (c.auditHash IS NULL OR c.auditHash = '')
            """)
    List<String> findDistinctUserIdsWithMissingAuditHashes();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ConsentRecord c WHERE c.userId = :userId ORDER BY c.createdAt ASC, c.id ASC")
    List<ConsentRecord> findByUserIdForUpdate(@Param("userId") String userId);

    @Modifying
    @Query("""
            UPDATE ConsentRecord c
            SET c.previousHash = :previousHash, c.auditHash = :auditHash
            WHERE c.id = :id
              AND (c.previousHash IS NULL OR c.previousHash = '')
              AND (c.auditHash IS NULL OR c.auditHash = '')
            """)
    int backfillAuditHashes(
            @Param("id") Long id,
            @Param("previousHash") String previousHash,
            @Param("auditHash") String auditHash
    );
}
