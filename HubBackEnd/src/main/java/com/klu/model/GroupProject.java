package com.klu.model;

import jakarta.persistence.JoinColumn;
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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@JsonIgnoreProperties(ignoreUnknown = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name="groupProject", uniqueConstraints = {
    @UniqueConstraint(name = "uk_group_project_request", columnNames = {"team_lead", "submission_key"}),
    @UniqueConstraint(name = "uk_group_project_repository", columnNames = {"team_lead", "active_repository"})
})
public class GroupProject {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer groupProjectId;

    private String project_name;

    @ManyToMany
    @JoinTable(name = "group_project_students",joinColumns = @JoinColumn(name = "group_project_id"),inverseJoinColumns = @JoinColumn(name = "student_id"))
    List<Student> studentList;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Pattern(regexp = "^(https://)?(www\\.)?github\\.com/.*$", message = "Must be a valid GitHub URL")
    @Column(length=100, nullable = false)
    private String githubUrl;
    private String liveUrl;

    @OneToMany(mappedBy = "groupProject", cascade = CascadeType.ALL)
    private List<GroupProjectLikes> likes;

    @JsonIgnore
    @OneToMany(mappedBy = "groupProject", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProjectDiscussion> discussions;

    @Transient
    public int getLikeCount() { return likes == null ? 0 : likes.size(); }



    @ManyToOne
    @JoinColumn(name="teamLead")
    private Student teamLead;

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
    @OneToMany(mappedBy = "groupProject", cascade = CascadeType.ALL, orphanRemoval = true)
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
