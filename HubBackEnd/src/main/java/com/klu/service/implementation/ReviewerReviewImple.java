package com.klu.service.implementation;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.klu.dto.ReviewFeedbackDto;
import com.klu.dto.ReviewerReviewHistoryDto;
import com.klu.model.GroupProject;
import com.klu.model.Project;
import com.klu.model.ProjectReview;
import com.klu.model.ProjectStatus;
import com.klu.model.Reviewer;
import com.klu.model.Student;
import com.klu.repository.GroupProjectRepo;
import com.klu.repository.ProjectRepo;
import com.klu.repository.ProjectReviewRepo;
import com.klu.repository.StudentRepo;
import com.klu.service.ActivityService;
import com.klu.service.CurrentReviewerService;
import com.klu.service.NotificationService;
import com.klu.service.ReviewerReviewService;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

@Service
public class ReviewerReviewImple implements ReviewerReviewService {

    @Autowired
    private ProjectRepo projectRepo;

    @Autowired
    private GroupProjectRepo groupProjectRepo;

    @Autowired
    private ProjectReviewRepo projectReviewRepo;

    @Autowired
    private CurrentReviewerService currentReviewer;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private JavaMailSender sender;

    @Autowired
    private StudentRepo studentRepo;

    private final ScheduledExecutorService cleanupScheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "rejected-project-cleanup");
                thread.setDaemon(true);
                return thread;
            });
    @Value("${spring.mail.username}")
    private String mailUsername;

    @PostConstruct
    public void startRejectedProjectCleanup() {
        cleanupScheduler.scheduleAtFixedRate(this::deleteExpiredRejectedProjects,1,1,TimeUnit.DAYS);
    }

    @PreDestroy
    public void stopRejectedProjectCleanup() {
        cleanupScheduler.shutdownNow();
    }

    @Override
    @Transactional
    public String approveProject(Integer projectId, ReviewFeedbackDto request) {
        return reviewProject(projectId, ProjectStatus.APPROVED, request == null ? null : request.getFeedback());
    }

    @Override
    @Transactional
    public String rejectProject(Integer projectId, ReviewFeedbackDto request) {
        String feedback = request == null ? null : request.getFeedback();
        if (feedback == null || feedback.trim().isEmpty()) {
            throw new IllegalArgumentException("Feedback is required when rejecting a project");
        }
        return reviewProject(projectId, ProjectStatus.REJECTED, feedback.trim());
    }

    @Override
    @Transactional
    public String approveGroupProject(Integer groupProjectId, ReviewFeedbackDto request) {
        return reviewGroupProject(groupProjectId, ProjectStatus.APPROVED,
                request == null ? null : request.getFeedback());
    }

    @Override
    @Transactional
    public String rejectGroupProject(Integer groupProjectId, ReviewFeedbackDto request) {
        String feedback = request == null ? null : request.getFeedback();
        if (feedback == null || feedback.trim().isEmpty()) {
            throw new IllegalArgumentException("Feedback is required when rejecting a group project");
        }
        return reviewGroupProject(groupProjectId, ProjectStatus.REJECTED, feedback.trim());
    }

    @Override
    @Transactional
    public String requestProjectChanges(Integer projectId, ReviewFeedbackDto request) {
        return reviewProject(projectId, ProjectStatus.RESUBMIT, requiredFeedback(request));
    }

    @Override
    @Transactional
    public String requestGroupProjectChanges(Integer groupProjectId, ReviewFeedbackDto request) {
        return reviewGroupProject(groupProjectId, ProjectStatus.RESUBMIT, requiredFeedback(request));
    }

    private String requiredFeedback(ReviewFeedbackDto request) {
        String feedback = request == null ? null : request.getFeedback();
        if (feedback == null || feedback.isBlank() || feedback.trim().length() > 250) {
            throw new IllegalArgumentException("Feedback between 1 and 250 characters is required");
        }
        return feedback.trim();
    }

    private Reviewer ensureAssignedReviewer(Integer assignedReviewerId) {
        Reviewer reviewer = currentReviewer.getCurrentReviewer();
        if (assignedReviewerId != null && !assignedReviewerId.equals(reviewer.getReviewerId())) {
            throw new com.klu.exception.ForbiddenException("This project belongs to another reviewer");
        }
        return reviewer;
    }

    private String reviewProject(Integer projectId, ProjectStatus newStatus, String feedback) {
        Project project = projectRepo.findLockedById(projectId)
                .orElseThrow(() -> new com.klu.exception.ResourceNotFoundException("Project not found"));
        ensurePending(project.getStatus(), "Project");

        Reviewer reviewer = ensureAssignedReviewer(project.getAssignedReviewerId());
        project.setStatus(newStatus);
        if (newStatus == ProjectStatus.RESUBMIT) {
            project.setAssignedReviewerId(reviewer.getReviewerId());
            project.setRevisionFeedback(feedback);
            project.setChangesRequestedAt(LocalDateTime.now());
        }
        projectRepo.save(project);

        saveReview(reviewer, project, null,
                ProjectStatus.PENDING_REVIEW, newStatus, feedback);
        if (newStatus == ProjectStatus.APPROVED) {
            activityService.createActivity(project.getStudent(), "PROJECT_CREATED", project.getProjectName());
        }
        sendDecisionNotification(project.getStudent(), project.getProjectName(), newStatus, feedback,
                project.getChoice(), project.getDescription(), project.getLiveUrl(), project.getGithubUrl(), reviewer);
        return newStatus == ProjectStatus.RESUBMIT ? "Changes requested successfully"
                : "Project " + newStatus.name().toLowerCase() + " successfully";
    }

    private String reviewGroupProject(Integer groupProjectId, ProjectStatus newStatus, String feedback) {
        GroupProject project = groupProjectRepo.findLockedById(groupProjectId)
                .orElseThrow(() -> new com.klu.exception.ResourceNotFoundException("Group project not found"));
        ensurePending(project.getStatus(), "Group project");

        Reviewer reviewer = ensureAssignedReviewer(project.getAssignedReviewerId());
        project.setStatus(newStatus);
        if (newStatus == ProjectStatus.RESUBMIT) {
            project.setAssignedReviewerId(reviewer.getReviewerId());
            project.setRevisionFeedback(feedback);
            project.setChangesRequestedAt(LocalDateTime.now());
        }
        groupProjectRepo.save(project);

        saveReview(reviewer, null, project,
                ProjectStatus.PENDING_REVIEW, newStatus, feedback);
        if (newStatus == ProjectStatus.APPROVED) {
            activityService.createActivity(project.getTeamLead(), "GROUP_PROJECT_CREATED", project.getProject_name());
        }
        sendDecisionNotification(project.getTeamLead(), project.getProject_name(), newStatus, feedback,
                project.getChoice(), project.getDescription(), project.getLiveUrl(), project.getGithubUrl(), reviewer);
        return newStatus == ProjectStatus.RESUBMIT ? "Changes requested successfully"
                : "Group project " + newStatus.name().toLowerCase() + " successfully";
    }

    private void ensurePending(ProjectStatus status, String type) {
        if (status != ProjectStatus.PENDING_REVIEW) {
            throw new com.klu.exception.ConflictException(type + " is not awaiting review");
        }
    }

    private void saveReview(Reviewer reviewer, Project project, GroupProject groupProject,
            ProjectStatus previousStatus, ProjectStatus newStatus, String feedback) {
        ProjectReview review = new ProjectReview();
        review.setReviewer(reviewer);
        review.setProject(project);
        review.setGroupProject(groupProject);
        review.setPreviousStatus(previousStatus);
        review.setNewStatus(newStatus);
        review.setFeedback(feedback);
        review.setReviewedAt(LocalDateTime.now());
        projectReviewRepo.save(review);
    }

    private void sendDecisionNotification(Student student, String projectName,
            ProjectStatus status, String feedback, String choice, String description,
            String liveUrl, String githubUrl, Reviewer reviewer) {
        if (status == ProjectStatus.RESUBMIT) {
            notificationService.createNotification(student, student,
                    "Changes requested. Open your profile to read the feedback, update and resubmit your project.", projectName);
            SimpleMailMessage revisionMail = new SimpleMailMessage();
            revisionMail.setTo(student.getStudentEmail());
            revisionMail.setSubject("Project changes requested • KL Innovation Hub");
            revisionMail.setText("Changes were requested for " + projectName + ".\n\n"
                    + "Reviewer feedback:\n" + feedback
                    + "\n\nReviewer details:\n"
                    + "Name: " + reviewerDetail(reviewer.getUser().getName()) + "\n"
                    + "Email: " + reviewerDetail(reviewer.getUser().getMail()) + "\n"
                    + "Designation: " + reviewerDetail(reviewer.getDesignation()) + "\n"
                    + "Department: " + reviewerDetail(reviewer.getDepartment())
                    + "\n\nOpen your profile to update and resubmit to the same reviewer.");
            sender.send(revisionMail);
            return;
        }
        String message = status == ProjectStatus.APPROVED
                ? "Your project has been approved."
                : "Your project has been rejected.";

        notificationService.createNotification(student, student, message, projectName);

        if (status == ProjectStatus.APPROVED) {
            sendApprovalEmail(student, projectName);
            sendInterestedDomainEmails(projectName, choice, student.getStudentId(), student.getStudent_name(), description);
        } else {
            sendRejectionEmail(student, projectName, feedback);
        }
    }
    
    private String reviewerDetail(String value) {
        return value == null || value.isBlank() ? "Not provided" : value;
    }

    private void sendInterestedDomainEmails(String projectName, String choice, Long submitterStudentId, String submitterName,
            String description) {
        if (choice == null || choice.isBlank()) return;
        for (Student student : studentRepo.findByInterestedDomain(choice)) {
            if (student.getStudentId().equals(submitterStudentId)) continue;
            if (student.getStudentEmail() == null || student.getStudentEmail().isBlank()) continue;
            try {
                SimpleMailMessage message = new SimpleMailMessage();
                message.setTo(student.getStudentEmail());
                message.setSubject("New Project in Your Interested Domain • KL Innovation Hub");
                message.setText(
                        "Hello " + student.getStudent_name() + ",\n\n" +
                        "A new project matching your interested domain has been approved on KL Innovation Hub.\n\n" +
                        "Project Name: " + projectName + "\n" +
                        "Domain: " + choice + "\n" +
                        "Submitted By: " + submitterName + "\n" +
                        "Description: " + (description == null || description.isBlank() ? "No description provided." : description) + "\n\n" +
                        "To know more, visit:\n" +
                        "https://klinnovationhub.app/\n\n" +
                        "— KL Innovation Hub"
                );
                sender.send(message);
            } catch (RuntimeException ignored) {
                // Interest notification failure must not roll back an approved project.
            }
        }
    }

    private void sendApprovalEmail(Student student, String projectName) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(student.getStudentEmail());
        message.setSubject("Project Approved • KL Innovation Hub");
        message.setText(
                "Hello " + student.getStudent_name() + ",\n\n" +
                "Your project \"" + projectName + "\" has been approved " +
                "by the KL Innovation Hub project review committee.\n\n" +
                "Your project is now approved and can be showcased on KL Innovation Hub.\n\n" +
                "Share the win! Ask friends to like your project and climb the leaderboard with you.\n"+
                "Thank you for contributing to the Innovation Hub.\n\n" +
                "— KL Innovation Hub"
        );
        sender.send(message);
    }

    private void sendRejectionEmail(Student student, String projectName, String feedback) {
    	SimpleMailMessage message = new SimpleMailMessage();
    	message.setFrom(mailUsername);
    	message.setTo(student.getStudentEmail());
        message.setSubject("Project Review Update • KL Innovation Hub");
        message.setText(
                "Hello " + student.getStudent_name() + ",\n\n" +
                "Your project \"" + projectName + "\" has been rejected by the KL Innovation Hub project review committee.\n\n" +
                "Reviewer feedback:\n" + feedback + "\n\n" +
                "You can improve the project and submit it again according to the project review rules.\n\n" +
                "— KL Innovation Hub"
        );
        sender.send(message);
    }

    private void deleteExpiredRejectedProjects() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(30);

        projectReviewRepo.findAll().stream()
                .filter(review -> review.getNewStatus() == ProjectStatus.REJECTED)
                .filter(review -> review.getReviewedAt() != null && review.getReviewedAt().isBefore(cutoff))
                .forEach(this::deleteExpiredProject);
    }

    private void deleteExpiredProject(ProjectReview review) {
        if (review.getProject() != null) {
            Project project = review.getProject();
            if (project.getStatus() == ProjectStatus.REJECTED) projectRepo.deleteById(project.getProjectId());
            return;
        }

        if (review.getGroupProject() != null) {
            GroupProject groupProject = review.getGroupProject();
            if (groupProject.getStatus() == ProjectStatus.REJECTED) groupProjectRepo.deleteById(groupProject.getGroupProjectId());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewerReviewHistoryDto> getReviewHistory() {
        Reviewer reviewer = currentReviewer.getCurrentReviewer();
        return projectReviewRepo.findByReviewerOrderByReviewedAtDesc(reviewer).stream().map(ReviewerReviewHistoryDto::fromEntity).toList();
    }
    
    public List<Object[]> getTopFacultyReviewers() {
        return projectReviewRepo.findTopFacultyReviewers(PageRequest.of(0, 3));
    }
}
