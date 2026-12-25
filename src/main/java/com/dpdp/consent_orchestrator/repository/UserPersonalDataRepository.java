package com.dpdp.consent_orchestrator.repository;

import com.dpdp.consent_orchestrator.entity.UserPersonalData;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserPersonalDataRepository extends JpaRepository<UserPersonalData, Long> {

    Optional<UserPersonalData> findByUserId(String userId);

    @Modifying
    @Transactional
    @Query("DELETE FROM UserPersonalData u WHERE u.userId = :userId")
    void deleteByUserId(@Param("userId") String userId);
}
