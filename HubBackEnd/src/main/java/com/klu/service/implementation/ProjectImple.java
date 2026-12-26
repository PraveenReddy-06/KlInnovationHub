package com.klu.service.implementation;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.klu.exception.ForbiddenException;
import com.klu.exception.ResourceNotFoundException;
import com.klu.model.Project;
import com.klu.model.ProjectStatus;
import com.klu.model.Student;
import com.klu.model.SubmissionMetadata;
import com.klu.repository.ProjectRepo;
import com.klu.repository.ReviewerRepo;
import com.klu.service.ActivityService;
import com.klu.service.CurrentUserService;
import com.klu.service.NotificationService;
import com.klu.service.ProjectSubmissionGuard;

@Service
public class ProjectImple implements com.klu.service.ProjectService {

	private static final String SUBMITTED = "Project Submitted Sucessfully";

	@Autowired ProjectSubmissionGuard submissionGuard;
	@Autowired ProjectRepo projectRepo;
	@Autowired CurrentUserService currentUser;
	@Autowired com.klu.service.CurrentReviewerService currentReviewer;
	@Autowired ActivityService activityService;
	@Autowired NotificationService notificationService;
	@Autowired ReviewerRepo reviewerRepo;
	@Autowired ReviewerEmailService reviewerEmailService;

	@Override
	@Transactional
	public String SubmitProject(Project p, Long id) {
		if (p.getSubmission() == null) p.setSubmission(new SubmissionMetadata());
		var claim = submissionGuard.claim(id, p.getGithubUrl(), p.getSubmission(), false);
		if (claim.isEmpty()) return SUBMITTED;
		Student student = claim.get();

		p.setStudent(student);
		p.setStatus(ProjectStatus.PENDING_REVIEW);
		projectRepo.save(p);
		notificationService.createNotification(student, student, "Your project has been submitted for review.", p.getProjectName());
		reviewerEmailService.notifyMatchingReviewers(p.getProjectName(), p.getChoice(), p.getDescription(),
				p.getTech1(), p.getTech2(), p.getTech3());
		return SUBMITTED;
	}

	@Override public List<Project> getLatestSubmissions() { return projectRepo.findTop5ByStatusOrderByProjectIdDesc(ProjectStatus.APPROVED); }
	@Override public List<Project> getAllProjects() { return projectRepo.findByStatus(ProjectStatus.APPROVED); }
	@Override public List<Project> getProjectsByYear(int year) { return projectRepo.findByStatusAndStudentYear(ProjectStatus.APPROVED, year); }
	@Override public List<Project> getProjectsByBranch(String bname) { return projectRepo.findByStatusAndStudentBranch(ProjectStatus.APPROVED, bname); }
	@Override public List<Project> getProjectsByid(long id) { return projectRepo.findByStudentStudentId(id).stream().filter(project -> project.getStatus() == ProjectStatus.APPROVED).collect(Collectors.toList()); }
	@Override public List<Project> getProjectsByBranchAndYear(String branch, Integer year) { return projectRepo.findByStatusAndStudentBranchAndStudentYear(ProjectStatus.APPROVED, branch, year); }

	public List<Project> getPendingProjects() { return projectRepo.findReviewQueue(currentReviewer.getCurrentReviewer().getReviewerId()); }

	public List<Project> getRecommendedProjects(String choice1, String choice2, String choice3) {
        Integer reviewerId = currentReviewer.getCurrentReviewer().getReviewerId();
        List<String> choices = Arrays.asList(choice1, choice2, choice3).stream()
                .filter(choice -> choice != null && !choice.isBlank()).toList();
        return projectRepo.findReviewQueue(reviewerId).stream()
                .filter(p -> reviewerId.equals(p.getAssignedReviewerId()) || choices.contains(p.getChoice()))
                .toList();
	}

	@Override
	public String deleteProjectsById(int projectId) {
		Project p = projectRepo.findById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
		long currentUserId = currentUser.getCurrentStudent().getStudentId();
		if (!p.getStudent().getStudentId().equals(currentUserId)) throw new ForbiddenException("Not authorized");
		projectRepo.delete(p);
		return "Project Deleted Sucessfully";
	}
	
	@Override
	public List<Project> getMyPendingProjects() {
	    Long studentId = currentUser.getCurrentStudent().getStudentId();

	    return projectRepo.findByStudentStudentId(studentId)
	            .stream()
	            .filter(project -> project.getStatus() == ProjectStatus.PENDING_REVIEW || project.getStatus() == ProjectStatus.RESUBMIT)
	            .collect(Collectors.toList());
	}
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public String resubmitProject(Integer id, com.klu.dto.ProjectResubmitDto request) {
        Project project = projectRepo.findLockedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!project.getStudent().getStudentId().equals(currentUser.getCurrentStudent().getStudentId())) {
            throw new ForbiddenException("Only the project owner can resubmit this project");
        }
        if (project.getStatus() != ProjectStatus.RESUBMIT || project.getAssignedReviewerId() == null) {
            throw new com.klu.exception.ConflictException("This project is not awaiting resubmission");
        }
        submissionGuard.checkRevisionUrl(project.getStudent().getStudentId(),
                project.getGithubUrl(), request.getGithubUrl());
        project.setProjectName(request.getProjectName());
        project.setDescription(request.getDescription());
        project.setGithubUrl(request.getGithubUrl());
        project.setLiveUrl(request.getLiveUrl());
        project.setChoice(request.getChoice());
        project.setTech1(request.getTech1());
        project.setTech2(request.getTech2());
        project.setTech3(request.getTech3());
        project.setResubmittedAt(LocalDateTime.now());
        project.setStatus(ProjectStatus.PENDING_REVIEW);
        projectRepo.save(project);
        return "Project resubmitted to the same reviewer successfully";
    }

}
