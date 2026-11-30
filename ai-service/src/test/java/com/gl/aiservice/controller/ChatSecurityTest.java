package com.gl.aiservice.controller;

import com.gl.aiservice.config.SecurityConfig;
import com.gl.aiservice.dto.ApiModels;
import com.gl.aiservice.service.ChatService;
import com.gl.aiservice.service.PatientIndex;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@WebMvcTest(controllers=ChatController.class, properties={"app.internal-token=test-secret", "spring.cloud.consul.enabled=false"})
@Import(SecurityConfig.class)
class ChatSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean ChatService chat;
    @MockitoBean PatientIndex index;
    MockHttpServletRequestBuilder trusted(MockHttpServletRequestBuilder request) {
        return request.header("X-Internal-Token","test-secret").header("X-User-Email","admin").header("X-User-Role","ROLE_ADMIN");
    }
    @Test void adminChatUsesAuthenticatedIdentity() throws Exception {
        when(chat.chat(any(),eq("admin"))).thenReturn(new ApiModels.ChatResponse("4 patients", "s", java.time.Instant.now()));
        mvc.perform(trusted(post("/api/ai/chat")).contentType("application/json").content("{\"message\":\"counts?\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.response").value("4 patients"));
    }
    @Test void forgedHeadersAndRegularUsersAreRejected() throws Exception {
        mvc.perform(post("/api/ai/chat").header("X-User-Role","ROLE_ADMIN").header("X-User-Email","admin")
                .contentType("application/json").content("{\"message\":\"counts?\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ai/chat").header("X-Internal-Token","test-secret").header("X-User-Email","user").header("X-User-Role","ROLE_USER")
                .contentType("application/json").content("{\"message\":\"counts?\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(chat,index);
    }
    @Test void validationAndClearSession() throws Exception {
        mvc.perform(trusted(post("/api/ai/chat")).contentType("application/json").content("{\"message\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(trusted(delete("/api/ai/session/s"))).andExpect(status().isNoContent());
        verify(chat).clear("admin","s");
    }
    @Test void providerFailuresAreSanitized() throws Exception {
        when(chat.chat(any(),any())).thenThrow(new IllegalStateException("private provider details"));
        mvc.perform(trusted(post("/api/ai/chat")).contentType("application/json").content("{\"message\":\"counts?\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private provider"))));
    }
}
