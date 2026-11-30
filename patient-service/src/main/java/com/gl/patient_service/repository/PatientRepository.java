package com.gl.patient_service.repository;

import com.gl.patient_service.model.Patient;
import com.gl.patient_service.dto.PatientStatisticsDTO;
import com.gl.patient_service.model.PatientStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface PatientRepository extends JpaRepository<Patient, UUID> {

    // One statement keeps the total and status counts consistent during concurrent updates.
    @Query("""
            select new com.gl.patient_service.dto.PatientStatisticsDTO(
                count(p),
                count(case when p.status = com.gl.patient_service.model.PatientStatus.ACTIVE then 1 end),
                count(case when p.status = com.gl.patient_service.model.PatientStatus.PENDING then 1 end),
                count(case when p.status = com.gl.patient_service.model.PatientStatus.FAILED then 1 end))
            from Patient p
            """)
    PatientStatisticsDTO getStatistics();

    java.util.Optional<Patient> findByEmail(String email);

    boolean existsByEmail(String email);
    boolean existsByEmailAndIdNot(String email, UUID id);

    Page<Patient> findAll(Pageable pageable);
    Page<Patient> findByDiagnosisAndStatus(
            String diagnosis, PatientStatus status, Pageable pageable);
    Page<Patient> findByDiagnosis(String diagnosis, Pageable pageable);
    Page<Patient> findByStatus(PatientStatus status, Pageable pageable);

    @Modifying(clearAutomatically = true)
    @Query("update Patient p set p.status = :failed where p.id = :id and p.status = :pending")
    int markFailedIfPending(@Param("id") UUID id,
                            @Param("failed") PatientStatus failed,
                            @Param("pending") PatientStatus pending);
}
