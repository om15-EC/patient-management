package com.gl.patient_service.controller;
import com.gl.patient_service.repository.PatientRepository;
import com.gl.patient_service.model.Patient;
import com.gl.patient_service.model.PatientStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class PatientAiControllerTest {
    @Test void exactLookupReturnsStatusAndExcludesSensitiveFields() throws Exception {
        var repository = mock(PatientRepository.class);
        var patient = new Patient(); patient.setId(UUID.randomUUID()); patient.setName("Demo");
        patient.setEmail("demo@example.com"); patient.setStatus(PatientStatus.ACTIVE); patient.setAddress("hidden address");
        when(repository.findByEmail("demo@example.com")).thenReturn(Optional.of(patient));
        var mvc = MockMvcBuilders.standaloneSetup(new PatientAiController(repository)).build();
        mvc.perform(get("/patients/ai/by-email").param("email","demo@example.com"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.address").doesNotExist()).andExpect(jsonPath("$.dateOfBirth").doesNotExist());
        mvc.perform(get("/patients/ai/by-email").param("email","missing@example.com")).andExpect(status().isNotFound());
    }
    @Test void excessivePageSizeIsRejected() throws Exception {
        var repository = mock(PatientRepository.class);
        var mvc = MockMvcBuilders.standaloneSetup(new PatientAiController(repository)).build();
        mvc.perform(get("/patients/ai").param("size","101")).andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }
}
