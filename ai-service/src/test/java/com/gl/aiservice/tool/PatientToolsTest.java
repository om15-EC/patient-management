package com.gl.aiservice.tool;

import com.gl.aiservice.client.PatientClient;
import com.gl.aiservice.dto.ApiModels;
import com.gl.aiservice.service.PatientIndex;

import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class PatientToolsTest {
    @Test void springAiDispatchesToolWithBoundIdentity() {
        var client = mock(PatientClient.class);
        when(client.statistics("admin")).thenReturn(new ApiModels.Statistics(4,2,1,1));
        var tools = ToolCallbacks.from(new PatientTools(client, mock(PatientIndex.class), "admin"));
        var callback = java.util.Arrays.stream(tools).filter(t -> t.getToolDefinition().name().equals("getSystemStats")).findFirst().orElseThrow();
        String json = callback.call("{}");
        assertTrue(json.contains("\"total\":4"));
        verify(client).statistics("admin");
    }
    @Test void missingPatientIsNotFoundAndToolCallsAreBounded() {
        var client = mock(PatientClient.class);
        var tools = new PatientTools(client, mock(PatientIndex.class), "admin");
        assertEquals(java.util.Map.of("status", "NOT_FOUND"), tools.getPatientByEmail("absent@example.com"));
        for (int i=0; i<7; i++) tools.getSystemStats();
        assertThrows(IllegalStateException.class, tools::getSystemStats);
    }
}
