package com.gl.aiservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ApiModels {
    private ApiModels() {
    }

    public record ChatRequest(@NotBlank @Size(max = 4000) String message,
                              @Pattern(regexp = "[A-Za-z0-9_-]{1,80}") String sessionId) {
    }

    public record ChatResponse(String response, String sessionId, Instant timestamp) {
    }

    public record Patient(String id, String name, String email, String diagnosis,
                          String country, String status, String registeredDate) {
    }

    public record PatientsPage(List<Patient> content, int pageNumber, int pageSize,
                               long totalElements, int totalPages, boolean last, boolean first) {
    }

    public record Statistics(long total, long active, long pending, long failed) {
    }

    public record Analytics(long totalPatients, long todayRegistrations, long thisMonthRegistrations) {
    }
}
