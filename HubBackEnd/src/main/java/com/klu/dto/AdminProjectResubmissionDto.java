package com.klu.dto;

import java.time.LocalDateTime;

import com.klu.model.ProjectStatus;

/** Read-only admin view; never serializes student, reviewer or account entities. */
public record AdminProjectResubmissionDto(
        String type,
        Integer projectId,
        String projectName,
        ProjectStatus status,
        LocalDateTime changesRequestedAt,
        LocalDateTime resubmittedAt,
        String revisionFeedback,
        Long studentId,
        String studentName,
        String studentEmail,
        Integer reviewerId,
        String reviewerName,
        String reviewerEmail,
        String reviewerDesignation,
        String reviewerDepartment) {
}
