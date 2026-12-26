package com.klu.model;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.ObjectWriter;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;

@Embeddable
@Getter
public class SubmissionMetadata {
    private static final ObjectWriter REQUEST_WRITER = JsonMapper.builder()
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY).build().writer();

    @Column(name = "submitted_at", updatable = false)
    private LocalDateTime submittedAt;

    @Column(name = "submission_key", length = 36, updatable = false)
    private String submissionKey;

    @Column(name = "submission_fingerprint", length = 64, updatable = false)
    private String submissionFingerprint;

    @Column(name = "active_repository", length = 100)
    private String activeRepository;

    // Fingerprint the allowlisted creation DTO, never a managed entity or its associations.
    public static SubmissionMetadata from(UUID key, Object request) {
        SubmissionMetadata metadata = new SubmissionMetadata();
        if (key != null) {
            metadata.submissionKey = key.toString();
            try {
                byte[] bytes = REQUEST_WRITER.writeValueAsBytes(request);
                metadata.submissionFingerprint = HexFormat.of().formatHex(
                        MessageDigest.getInstance("SHA-256").digest(bytes));
            } catch (JsonProcessingException | NoSuchAlgorithmException error) {
                throw new IllegalStateException("Cannot identify project submission", error);
            }
        }
        return metadata;
    }

    public void submitted(LocalDateTime now, String githubUrl) {
        submittedAt = now;
        activeRepository = repositoryKey(githubUrl);
    }

    public void updateRepository(ProjectStatus status, String githubUrl) {
        activeRepository = status == ProjectStatus.REJECTED ? null : repositoryKey(githubUrl);
    }

    public static String repositoryKey(String url) {
        if (url == null || url.isBlank()) return null;
        return url.trim().toLowerCase(Locale.ROOT)
                .replaceFirst("^(https?://)?(www[.])?github[.]com/", "")
                .split("[?#]", 2)[0].replaceFirst("/+$", "").replaceFirst("[.]git$", "");
    }
}
