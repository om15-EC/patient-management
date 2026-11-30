package com.gl.patient_service.controller;

import com.gl.patient_service.model.Patient;
import com.gl.patient_service.model.PatientStatus;
import com.gl.patient_service.repository.PatientRepository;
import com.gl.patient_service.dto.PageResponseDTO;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;

/** Fresh, minimal records for the admin assistant. No addresses or birth dates. */
@RestController
@RequestMapping("/patients/ai")
public class PatientAiController {
    private final PatientRepository repository;
    public PatientAiController(PatientRepository repository) { this.repository = repository; }

    public record PatientView(UUID id, String name, String email, String diagnosis,
                              String country, PatientStatus status, java.time.LocalDate registeredDate) {
        static PatientView of(Patient p) {
            return new PatientView(p.getId(), p.getName(), p.getEmail(), p.getDiagnosis(),
                    p.getCountry(), p.getStatus(), p.getRegisteredDate());
        }
    }

    @GetMapping("/by-email")
    public PatientView byEmail(@RequestParam String email) {
        if (email.isBlank() || email.length() > 254) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return repository.findByEmail(email).map(PatientView::of)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/{id}")
    public PatientView byId(@PathVariable UUID id) {
        return repository.findById(id).map(PatientView::of)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping
    public PageResponseDTO<PatientView> search(@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size,
            @RequestParam(required=false) PatientStatus status,
            @RequestParam(required=false) String diagnosis) {
        if (page < 0 || size < 1 || size > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var paging = PageRequest.of(page, size, Sort.by("id"));
        var result = status != null && diagnosis != null ? repository.findByDiagnosisAndStatus(diagnosis, status, paging)
                : status != null ? repository.findByStatus(status, paging)
                : diagnosis != null ? repository.findByDiagnosis(diagnosis, paging) : repository.findAll(paging);
        return PageResponseDTO.of(result.map(PatientView::of));
    }
}
