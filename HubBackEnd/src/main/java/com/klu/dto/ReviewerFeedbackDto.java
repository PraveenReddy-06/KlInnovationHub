package com.klu.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReviewerFeedbackDto(Long id, String reviewerName, String reviewerDesignation, String content) {

    public record Submission(
            @NotBlank(message = "Enter feedback before posting.")
            @Size(max = 500, message = "Feedback must be 500 characters or fewer.")
            String content) {
    }

    public record FeedbackPage(List<ReviewerFeedbackDto> items, boolean hasNext) {
    }
}
