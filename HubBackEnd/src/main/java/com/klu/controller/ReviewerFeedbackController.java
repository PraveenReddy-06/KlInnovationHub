package com.klu.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.klu.dto.ReviewerFeedbackDto;
import com.klu.dto.ReviewerFeedbackDto.FeedbackPage;
import com.klu.dto.ReviewerFeedbackDto.Submission;
import com.klu.service.ReviewerFeedbackService;

import jakarta.validation.Valid;

@RestController
public class ReviewerFeedbackController {

    private final ReviewerFeedbackService feedback;

    public ReviewerFeedbackController(ReviewerFeedbackService feedback) {
        this.feedback = feedback;
    }

    @GetMapping("/public/reviewer-feedback")
    public FeedbackPage list(@RequestParam(defaultValue = "0") int page) {
        return feedback.list(page);
    }

    @GetMapping("/reviewer/feedback/me")
    public ResponseEntity<ReviewerFeedbackDto> getMine() {
        return feedback.getMine()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/reviewer/feedback/me")
    public ReviewerFeedbackDto saveMine(@Valid @RequestBody Submission submission) {
        return feedback.saveMine(submission.content());
    }
}
