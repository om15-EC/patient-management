package com.gl.aiservice.service;

import com.gl.aiservice.client.PatientClient;


import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

import static com.gl.aiservice.dto.ApiModels.*;

@Service
public class PatientIndex {
    private final PatientClient patients;
    private final VectorStore vectors;
    private final JdbcTemplate jdbc;
    private final ReentrantLock indexing = new ReentrantLock();

    public PatientIndex(PatientClient patients, VectorStore vectors, JdbcTemplate jdbc) {
        this.patients = patients;
        this.vectors = vectors;
        this.jdbc = jdbc;
    }

    public record IndexResult(int scanned, int embedded, int removed) {
    }

    public record SearchResult(boolean indexed, List<Patient> matches) {
    }

    public IndexResult rebuild(String owner) {
        if (!indexing.tryLock()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Indexing already running");
        // Cross-instance lock on a dedicated connection; never prune after an incomplete scan.
        try (var connection = Objects.requireNonNull(jdbc.getDataSource()).getConnection();
             var statement = connection.createStatement()) {
            try (var result = statement.executeQuery("SELECT pg_try_advisory_lock(40065010)")) {
                result.next();
                if (!result.getBoolean(1))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Indexing already running");
            }
            try {
                Set<String> seen = new HashSet<>();
                int embedded = 0;
                for (int page = 0; page < 1000; page++) {
                    PatientsPage batch = patients.search(null, null, page, 100, owner);
                    for (Patient patient : batch.content()) {
                        seen.add(patient.id());
                        Document document = toDocument(patient);
                        var hashes = jdbc.queryForList("SELECT metadata->>'hash' FROM vector_store_openai WHERE id = ?",
                                String.class, UUID.fromString(patient.id()));
                        if (hashes.isEmpty() || !Objects.equals(hashes.get(0), document.getMetadata().get("hash"))) {
                            vectors.add(List.of(document));
                            embedded++;
                        }
                    }
                    if (batch.last()) {
                        List<String> removed = jdbc.queryForList("SELECT id::text FROM vector_store_openai", String.class)
                                .stream().filter(id -> !seen.contains(id)).toList();
                        if (!removed.isEmpty()) vectors.delete(removed);
                        return new IndexResult(seen.size(), embedded, removed.size());
                    }
                }
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Index limit is 100000 patients");
            } finally {
                statement.execute("SELECT pg_advisory_unlock(40065010)");
            }
        } catch (java.sql.SQLException e) {
            throw new IllegalStateException("Index database unavailable", e);
        } finally {
            indexing.unlock();
        }
    }

    static Document toDocument(Patient patient) {
        // Identifiers are metadata only; addresses and birth dates never enter the index.
        String text = "Diagnosis: " + Objects.toString(patient.diagnosis(), "Unknown")
                + "\nCountry: " + Objects.toString(patient.country(), "Unknown");
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
            return Document.builder().id(patient.id()).text(text)
                    .metadata(Map.of("patientId", patient.id(), "hash", hash)).build();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public SearchResult search(String query, String owner) {
        if (query == null || query.isBlank() || query.length() > 1000)
            throw new IllegalArgumentException("Invalid semantic query");
        if (jdbc.queryForObject("SELECT count(*) FROM vector_store_openai", Long.class) == 0)
            return new SearchResult(false, List.of());
        var hits = vectors.similaritySearch(SearchRequest.builder().query(query).topK(5).similarityThreshold(0.7).build());
        List<Patient> current = new ArrayList<>();
        for (Document hit : Objects.requireNonNull(hits)) {
            Patient p = patients.byId(hit.getId(), owner);
            // Skip deleted or changed records until they are reindexed.
            if (p != null && Objects.equals(toDocument(p).getMetadata().get("hash"), hit.getMetadata().get("hash")))
                current.add(p);
        }
        return new SearchResult(true, current);
    }
}
