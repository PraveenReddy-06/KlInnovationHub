package com.klu.model;

import java.time.LocalDateTime;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "reviewer_feedback", indexes = @Index(name = "idx_reviewer_feedback_updated", columnList = "updated_at, id"))
public class ReviewerFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Reviewer reviewer;

    @Column(nullable = false, length = 500)
    private String content;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
