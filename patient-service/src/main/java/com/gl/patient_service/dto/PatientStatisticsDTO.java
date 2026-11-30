package com.gl.patient_service.dto;

public record PatientStatisticsDTO(long total, long active, long pending, long failed) {
}
