package com.gl.patient_service.controller;

import com.gl.patient_service.model.Patient;
import com.gl.patient_service.model.PatientStatus;
import com.gl.patient_service.repository.PatientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PatientAiControllerTest {

    private PatientRepository repository;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        repository = mock(PatientRepository.class);
        mvc = MockMvcBuilders.standaloneSetup(new PatientAiController(repository)).build();
    }

    private Patient patient(UUID id, PatientStatus status) {
        Patient p = new Patient();
        p.setId(id);
        p.setName("Demo");
        p.setEmail("demo@example.com");
        p.setStatus(status);
        p.setAddress("hidden address");
        return p;
    }

    // ---------- by-email (your existing test, now using the shared setup) ----------

    @Test
    void exactLookupReturnsStatusAndExcludesSensitiveFields() throws Exception {
        Patient patient = patient(UUID.randomUUID(), PatientStatus.ACTIVE);
        when(repository.findByEmail("demo@example.com")).thenReturn(Optional.of(patient));

        mvc.perform(get("/patients/ai/by-email").param("email", "demo@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.address").doesNotExist());

        mvc.perform(get("/patients/ai/by-email").param("email", "missing@example.com"))
                .andExpect(status().isNotFound());
    }

    // ---------- byId ----------

    @Test
    void byIdReturnsPatientWithoutSensitiveFields() throws Exception {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(patient(id, PatientStatus.ACTIVE)));

        mvc.perform(get("/patients/ai/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.address").doesNotExist());
    }

    @Test
    void byIdReturns404WhenPatientDoesNotExist() throws Exception {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        mvc.perform(get("/patients/ai/{id}", id))
                .andExpect(status().isNotFound());

        verify(repository).findById(id);
    }

    // TODO (yours) byIdRejectsIdThatIsNotAUuid: GET "/patients/ai/abc"

    @Test
    void byIdRejectsIdThatIsNotAUuid() throws Exception {
        mvc.perform(get("/patients/ai/{id}", "abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(repository);
    }

    // ---------- search: validation ----------

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,-5", "0,101"})
    void searchRejectsInvalidPaging(String page, String size) throws Exception {
        mvc.perform(get("/patients/ai").param("page", page).param("size", size))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @CsvSource({"0,1", "0,100"})
    void searchAcceptsBoundaryPaging(String page, String size) throws Exception {
        when(repository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/patients/ai").param("page", page).param("size", size))
                .andExpect(status().isOk());
    }

    // ---------- search: which repository method is called ----------

    @Test
    void searchWithoutFiltersCallsFindAll() throws Exception {
        Patient patient = patient(UUID.randomUUID(), PatientStatus.ACTIVE);
        when(repository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(patient)));

        mvc.perform(get("/patients/ai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Demo"))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(repository).findAll(any(Pageable.class));
        verifyNoMoreInteractions(repository);
    }

    @Test
    void searchWithStatusOnlyCallsFindByStatus() throws Exception {
        when(repository.findByStatus(eq(PatientStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/patients/ai").param("status", "ACTIVE"))
                .andExpect(status().isOk());

        verify(repository).findByStatus(eq(PatientStatus.ACTIVE), any(Pageable.class));
        verifyNoMoreInteractions(repository);
    }


    @Test
    void searchWithDiagnosisOnlyCallsFindByDiagnosis() throws Exception {
        String diagnosis = "Flu";
        when(repository.findByDiagnosis(eq(diagnosis), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/patients/ai").param("diagnosis", diagnosis))
                .andExpect(status().isOk());

        verify(repository).findByDiagnosis(eq(diagnosis), any(Pageable.class));
        verifyNoMoreInteractions(repository);

    }

    @Test
    void searchWithDiagnosisAndStatusCallsFindByDiagnosisAndStatus() throws Exception {
        String diagnosis = "Flu";
        when(repository.findByDiagnosisAndStatus(eq(diagnosis), eq(PatientStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/patients/ai").param("diagnosis", diagnosis)
                        .param("status", "ACTIVE"))
                .andExpect(status().isOk());

        verify(repository).findByDiagnosisAndStatus(eq(diagnosis), eq(PatientStatus.ACTIVE), any(Pageable.class));
        verifyNoMoreInteractions(repository);
    }


    // ---------- search: paging values reach the repository ----------

    @Test
    void searchPassesPageSizeAndSortToRepository() throws Exception {
        when(repository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/patients/ai").param("page", "2").param("size", "5"))
                .andExpect(status().isOk());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(captor.capture());
        Pageable paging = captor.getValue();
        assertEquals(2, paging.getPageNumber());
        assertEquals(5, paging.getPageSize());
        assertEquals(Sort.by("id"), paging.getSort());
    }
}