package com.gl.aiservice.service;

import com.gl.aiservice.client.PatientClient;
import com.gl.aiservice.dto.ApiModels;

import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class PatientIndexTest {
    @Test void documentIdIsStableAndNullableFieldsWork() {
        var p = new ApiModels.Patient("123", "Name", "private@example.com", null, null, "PENDING", "2026-01-01");
        var doc = PatientIndex.toDocument(p);
        assertEquals("123", doc.getId());
        assertFalse(doc.getText().contains("private@example.com"));
        assertEquals(doc.getMetadata(), PatientIndex.toDocument(p).getMetadata());
    }
    @Test void semanticSearchHydratesLiveRecordsAndDropsDeletedAndChangedHits() {
        var patients = mock(PatientClient.class); var vectors = mock(VectorStore.class); var jdbc = mock(JdbcTemplate.class);
        var original = new ApiModels.Patient("a", "Name", "a@example.com", "Asthma", "India", "PENDING", "2026-01-01");
        var current = new ApiModels.Patient("a", "Name", "a@example.com", "Asthma", "India", "ACTIVE", "2026-01-01");
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(PatientIndex.toDocument(original)));
        when(patients.byId("a", "admin")).thenReturn(current);
        var index = new PatientIndex(patients,vectors,jdbc);
        assertEquals("ACTIVE", index.search("lung issues", "admin").matches().get(0).status());
        when(patients.byId("a", "admin")).thenReturn(null);
        assertTrue(index.search("lung issues", "admin").matches().isEmpty());
        when(patients.byId("a", "admin")).thenReturn(new ApiModels.Patient("a", "Name", "a@example.com", "Diabetes", "India", "ACTIVE", "2026-01-01"));
        assertTrue(index.search("lung issues", "admin").matches().isEmpty());
    }
}
