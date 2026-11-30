package com.gl.aiservice.controller;

import com.gl.aiservice.service.ChatService;
import com.gl.aiservice.service.PatientIndex;

import jakarta.validation.Valid;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import static com.gl.aiservice.dto.ApiModels.*;

@RestController
@RequestMapping("/api/ai")
public class ChatController {
    private final ChatService chat;
    private final PatientIndex index;

    public ChatController(ChatService chat, PatientIndex index) {
        this.chat = chat;
        this.index = index;
    }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request, Principal principal) {
        return chat.chat(request, principal.getName());
    }

    @DeleteMapping("/session/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(@PathVariable String id, Principal principal) {
        chat.clear(principal.getName(), id);
    }

    @PostMapping("/index")
    public PatientIndex.IndexResult index(Principal principal) {
        return index.rebuild(principal.getName());
    }
}
