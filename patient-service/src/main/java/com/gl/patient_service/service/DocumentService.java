package com.gl.patient_service.service;

import org.apache.coyote.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

@Service
public class DocumentService {

    // Allowlist: content type -> file extension we choose ourselves (never trust the client's filename)
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "application/pdf", "pdf",
            "image/png", "png",
            "image/jpeg", "jpg");

    private final S3Client s3Client;
    private final PatientService patientService;

    @Value("${app.aws.s3.bucket}")
    private String bucket;

    public DocumentService(S3Client s3Client, PatientService patientService) {
        this.s3Client = s3Client;
        this.patientService = patientService;
    }

    public String upload(UUID patientId, MultipartFile file) throws IOException, BadRequestException {
        if (file.isEmpty()) {
            throw new BadRequestException("File must not be empty");
        }
        String extension = ALLOWED_TYPES.get(file.getContentType());
        if (extension == null) {
            throw new BadRequestException("Unsupported file type: " + file.getContentType());
        }

        patientService.getPatientById(patientId);

        String key = "patients/" + patientId + "/" + UUID.randomUUID() + "." + extension;

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(file.getContentType())
                .build();
        s3Client.putObject(request, RequestBody.fromInputStream(file.getInputStream(),file.getSize()));
        return key;
    }
}
