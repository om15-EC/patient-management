package com.gl.aiservice.tool;

import com.gl.aiservice.client.PatientClient;
import com.gl.aiservice.dto.ApiModels;
import com.gl.aiservice.service.PatientIndex;


import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.LoggerFactory;

/**
 * A fresh instance per request binds tools to a server-authenticated identity.
 */
public class PatientTools {
    private final PatientClient client;
    private final PatientIndex index;
    private final String owner;
    private final AtomicInteger calls = new AtomicInteger();

    public PatientTools(PatientClient client, PatientIndex index, String owner) {
        this.client = client;
        this.index = index;
        this.owner = owner;
    }

    private void check(String tool) {
        if (calls.incrementAndGet() > 8) throw new IllegalStateException("Tool call limit exceeded");
        LoggerFactory.getLogger(PatientTools.class).info("AI tool invoked: {}", tool);
    }

    @Tool(description = "Look up current patient data by exact email. Always call again for follow-up facts.")
    public Object getPatientByEmail(String email) {
        check("getPatientByEmail");
        if (email == null || email.isBlank() || email.length() > 254)
            throw new IllegalArgumentException("Invalid email");
        var patient = client.byEmail(email, owner);
        return patient == null ? Map.of("status", "NOT_FOUND") : patient;
    }

    @Tool(description = "List patients with optional exact diagnosis and status filters. Returns a bounded page and totalElements for the filter. Page starts at zero.")
    public ApiModels.PatientsPage searchPatients(@ToolParam(required = false) String status,
                                                 @ToolParam(required = false) String diagnosis, int page) {
        check("searchPatients");
        return client.search(status, diagnosis, page, 20, owner);
    }

    @Tool(description = "Get current database counts of all, active, pending and failed patient records. Not historical billing failures.")
    public ApiModels.Statistics getSystemStats() {
        check("getSystemStats");
        return client.statistics(owner);
    }

    @Tool(description = "Get event-based registrations today and this month from analytics; eventually consistent, not the current patient inventory.")
    public ApiModels.Analytics getAnalyticsSummary() {
        check("getAnalyticsSummary");
        return client.analytics(owner);
    }

    @Tool(description = "Find up to five approximate semantic patient matches, e.g. heart problems. Requires prior admin indexing. Never use to count or diagnose patients.")
    public PatientIndex.SearchResult searchPatientsSemantically(String query) {
        check("searchPatientsSemantically");
        return index.search(query, owner);
    }
}
