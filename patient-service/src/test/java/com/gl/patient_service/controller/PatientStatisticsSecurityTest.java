package com.gl.patient_service.controller;

import com.gl.patient_service.config.SecurityConfig;
import com.gl.patient_service.dto.PatientStatisticsDTO;
import com.gl.patient_service.service.IdempotencyService;
import com.gl.patient_service.service.PatientService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {PatientController.class, PatientAiController.class}, properties = {
        "app.security.internal-token=statistics-test-secret",
        "spring.cloud.consul.enabled=false"
})
@Import(SecurityConfig.class)
class PatientStatisticsSecurityTest {
    @Autowired
    private MockMvc mvc;
    @MockBean
    private com.gl.patient_service.repository.PatientRepository repository;
    @MockBean
    private PatientService patientService;
    @MockBean
    private IdempotencyService idempotencyService;

    @Test
    void trustedAdminGetsStatisticsJson() throws Exception {
        when(patientService.getStatistics()).thenReturn(new PatientStatisticsDTO(4, 2, 1, 1));
        mvc.perform(get("/patients/statistics")
                        .header("X-Internal-Token", "statistics-test-secret")
                        .header("X-User-Email", "admin@example.com")
                        .header("X-User-Role", "ROLE_ADMIN"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"total\":4,\"active\":2,\"pending\":1,\"failed\":1}"));
    }

    @Test
    void regularUserCannotReadStatistics() throws Exception {
        mvc.perform(get("/patients/statistics")
                        .header("X-Internal-Token", "statistics-test-secret")
                        .header("X-User-Email", "user@example.com")
                        .header("X-User-Role", "ROLE_USER"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(patientService);
    }

    @Test
    void forgedAdminHeadersWithoutValidInternalTokenAreRejected() throws Exception {
        for (String token : new String[]{"", "wrong-secret"}) {
            mvc.perform(get("/patients/statistics")
                            .header("X-Internal-Token", token)
                            .header("X-User-Email", "admin@example.com")
                            .header("X-User-Role", "ROLE_ADMIN"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(patientService);
    }

    @Test
    void aiReadEndpointsRequireAdmin() throws Exception {
        for (String path : new String[]{"/patients/ai", "/patients/ai/by-email?email=a@example.com"}) {
            mvc.perform(get(path).header("X-Internal-Token", "statistics-test-secret")
                    .header("X-User-Email", "user@example.com").header("X-User-Role", "ROLE_USER"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(repository);
    }

    @Test
    void anonymousRequestIsRejected() throws Exception {
        mvc.perform(get("/patients/statistics")).andExpect(status().isForbidden());
        verifyNoInteractions(patientService);
    }
}
