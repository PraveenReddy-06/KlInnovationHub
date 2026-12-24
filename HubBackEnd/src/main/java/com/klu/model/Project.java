package com.klu.model;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@JsonIgnoreProperties(ignoreUnknown = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name="project", uniqueConstraints = {
    @UniqueConstraint(name = "uk_project_request", columnNames = {"student_id", "submission_key"}),
    @UniqueConstraint(name = "uk_project_repository", columnNames = {"student_id", "active_repository"})
})
public class Project {
    @Id
    @GeneratedValue(strategy= GenerationType.IDENTITY)
    private Integer projectId;

    @JsonIgnoreProperties({"projects"})
    @ManyToOne
    @JoinColumn(name="studentId", nullable = false)
    private Student student;

    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectLikes> likes;

    @JsonIgnore
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectDiscussion> discussions;

    @Transient
    public int getLikeCount() { return likes == null ? 0 : likes.size(); }



    private String projectName;

    @Pattern(regexp = "^(https://)?(www\\.)?github\\.com/.*$",message = "Must be a valid GitHub URL")
    @Column(length=100, nullable = false)
    private String githubUrl;
    private String liveUrl;

    @Column(columnDefinition = "TEXT")
    private String description;
    private String choice;
    private String tech1;
    private String tech2;
    private String tech3;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "enum('PENDING_REVIEW','APPROVED','REJECTED','RESUBMIT') default 'APPROVED'")
    private ProjectStatus status;

    @JsonIgnore
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectReview> reviews;

    @JsonIgnore
    @Embedded
    private SubmissionMetadata submission;

    @PreUpdate
    private void updateRepositoryKey() {
        // Legacy projects can contain duplicates. Leave their new columns null.
        if (submission != null) submission.updateRepository(status, githubUrl);
    }

    private Integer assignedReviewerId;

    @Column(length = 250)
    private String revisionFeedback;

    private java.time.LocalDateTime changesRequestedAt;
    private java.time.LocalDateTime resubmittedAt;
}
