package com.klu.repository;

import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.klu.model.ReviewerFeedback;

public interface ReviewerFeedbackRepo extends JpaRepository<ReviewerFeedback, Long> {

    @EntityGraph(attributePaths = "reviewer.user")
    Slice<ReviewerFeedback> findAllByOrderByUpdatedAtDescIdDesc(Pageable pageable);

    Optional<ReviewerFeedback> findByReviewerReviewerId(Integer reviewerId);
}
