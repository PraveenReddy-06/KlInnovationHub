package com.klu.service;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.klu.dto.ReviewerFeedbackDto;
import com.klu.dto.ReviewerFeedbackDto.FeedbackPage;
import com.klu.exception.ForbiddenException;
import com.klu.model.Reviewer;
import com.klu.model.ReviewerFeedback;
import com.klu.repository.ReviewerFeedbackRepo;
import com.klu.repository.ReviewerRepo;

@Service
public class ReviewerFeedbackService {

    private static final int PAGE_SIZE = 6;

    private final CurrentReviewerService currentReviewer;
    private final ReviewerRepo reviewers;
    private final ReviewerFeedbackRepo feedback;

    public ReviewerFeedbackService(CurrentReviewerService currentReviewer, ReviewerRepo reviewers,
            ReviewerFeedbackRepo feedback) {
        this.currentReviewer = currentReviewer;
        this.reviewers = reviewers;
        this.feedback = feedback;
    }

    @Transactional(readOnly = true)
    public FeedbackPage list(int page) {
        var results = feedback.findAllByOrderByUpdatedAtDescIdDesc(PageRequest.of(page, PAGE_SIZE));
        return new FeedbackPage(results.map(ReviewerFeedbackService::toDto).getContent(), results.hasNext());
    }

    @Transactional(readOnly = true)
    public Optional<ReviewerFeedbackDto> getMine() {
        return feedback.findByReviewerReviewerId(currentReviewer.getCurrentReviewer().getReviewerId())
                .map(ReviewerFeedbackService::toDto);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReviewerFeedbackDto saveMine(String content) {
        Integer reviewerId = currentReviewer.getCurrentReviewer().getReviewerId();
        // Lock the reviewer row so concurrent first submissions cannot create two entries.
        Reviewer reviewer = reviewers.findLockedByReviewerId(reviewerId)
                .orElseThrow(() -> new ForbiddenException("Reviewer account not found"));
        ReviewerFeedback entry = feedback.findByReviewerReviewerId(reviewerId).orElseGet(ReviewerFeedback::new);
        entry.setReviewer(reviewer);
        entry.setContent(content.strip());
        entry.setUpdatedAt(LocalDateTime.now());
        return toDto(feedback.save(entry));
    }

    private static ReviewerFeedbackDto toDto(ReviewerFeedback entry) {
        Reviewer reviewer = entry.getReviewer();
        return new ReviewerFeedbackDto(entry.getId(), reviewer.getUser().getName(), reviewer.getDesignation(),
                entry.getContent());
    }
}
