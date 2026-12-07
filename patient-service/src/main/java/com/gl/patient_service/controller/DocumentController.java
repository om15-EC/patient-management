package com.gl.patient_service.controller;

import com.gl.patient_service.service.DocumentService;
import org.apache.coyote.BadRequestException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/patients")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping(value = "/{id}/documents" , consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> upload(@PathVariable UUID id,
                                                      @RequestParam("file") MultipartFile file) throws IOException, BadRequestException {

        String key = documentService.upload(id, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("key", key));
    }
}
