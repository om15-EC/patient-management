package com.gl.aiservice.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

import static com.gl.aiservice.dto.ApiModels.*;

@Component
public class PatientClient {
    private final RestClient client;
    private final String secret;

    public PatientClient(@org.springframework.beans.factory.annotation.Qualifier("serviceClientBuilder") RestClient.Builder builder, @Value("${app.internal-token}") String secret) {
        this.client = builder.build();
        this.secret = secret;
    }

    private <T> T get(String url, String owner, Class<T> type) {
        // URLs are already encoded by UriComponentsBuilder; do not encode them twice.
        T body = client.get().uri(java.net.URI.create(url)).header("X-Internal-Token", secret)
                .header("X-User-Email", owner).header("X-User-Role", "ROLE_ADMIN")
                .retrieve().body(type);
        if (body == null) throw new IllegalStateException("Empty service response");
        return body;
    }

    public Patient byEmail(String email, String owner) {
        try {
            return get(org.springframework.web.util.UriComponentsBuilder
                    .fromUriString("http://patient-service/patients/ai/by-email")
                    .queryParam("email", "{email}").encode().buildAndExpand(email).toUriString(), owner, Patient.class);
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        }
    }

    public Patient byId(String id, String owner) {
        java.util.UUID.fromString(id);
        try {
            return get("http://patient-service/patients/ai/" + id, owner, Patient.class);
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        }
    }

    public PatientsPage search(String status, String diagnosis, int page, int size, String owner) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page or size");
        if (status != null && !java.util.Set.of("ACTIVE", "PENDING", "FAILED").contains(status))
            throw new IllegalArgumentException("Status must be ACTIVE, PENDING or FAILED");
        var uri = org.springframework.web.util.UriComponentsBuilder.fromUriString("http://patient-service/patients/ai")
                .queryParam("page", page).queryParam("size", size);
        if (status != null) uri.queryParam("status", status);
        if (diagnosis != null) uri.queryParam("diagnosis", diagnosis);
        return get(uri.build().encode().toUriString(), owner, PatientsPage.class);
    }

    public Statistics statistics(String owner) {
        return get("http://patient-service/patients/statistics", owner, Statistics.class);
    }

    public Analytics analytics(String owner) {
        return get("http://analytics-service/api/analytics/summary", owner, Analytics.class);
    }
}
