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
import com.klu.model.GroupProject;
import com.klu.model.ProjectStatus;
import com.klu.model.Student;
import com.klu.model.SubmissionMetadata;
import com.klu.repository.GroupProjectRepo;
import com.klu.repository.StudentRepo;
import com.klu.service.ActivityService;
import com.klu.service.CurrentUserService;
import com.klu.service.GroupProjectService;
import com.klu.service.NotificationService;
import com.klu.service.ProjectSubmissionGuard;

@Service
public class GroupProjectImple implements GroupProjectService{

	private static final String SUBMITTED = "Group Project Submitted Sucessfully";

	@Autowired ProjectSubmissionGuard submissionGuard;
	@Autowired GroupProjectRepo groupProjectRepo;
	@Autowired StudentRepo studentRepo;
	@Autowired CurrentUserService currentUser;
	@Autowired com.klu.service.CurrentReviewerService currentReviewer;
	@Autowired ActivityService activityService;
	@Autowired NotificationService notificationService;
	@Autowired ReviewerEmailService reviewerEmailService;
	
	@Override
	@Transactional
	public String SubmitGroupProject(GroupProject p,Long teamLeadId) {
		if (p.getSubmission() == null) p.setSubmission(new SubmissionMetadata());
		var claim = submissionGuard.claim(teamLeadId, p.getGithubUrl(), p.getSubmission(), true);
		if (claim.isEmpty()) return SUBMITTED;
		Student s = claim.get();

		if (p.getStudentList() != null) {
			List<Student> managedStudents = p.getStudentList().stream().map((Student student) -> studentRepo.findById(student.getStudentId()).orElseThrow(() -> new ResourceNotFoundException("Student not found: " + student.getStudentId()))).collect(Collectors.toList());
			p.setStudentList(managedStudents);
		}
		p.setTeamLead(s);
		p.setStatus(ProjectStatus.PENDING_REVIEW);
		groupProjectRepo.save(p);
		notificationService.createNotification(s, s, "Your project has been submitted for review.", p.getProject_name());
		reviewerEmailService.notifyMatchingReviewers(p.getProject_name(), p.getChoice(), p.getDescription(),
				p.getTech1(), p.getTech2(), p.getTech3());
		return SUBMITTED;
	}

	@Override public List<GroupProject> getLatestGroupSubmissions() { return groupProjectRepo.findTop5ByStatusOrderByGroupProjectIdDesc(ProjectStatus.APPROVED); }
	@Override public List<GroupProject> getAllProjects() { return groupProjectRepo.findByStatus(ProjectStatus.APPROVED); }
	@Override public List<GroupProject> getProjectsByYear(Integer year) { return groupProjectRepo.findByStatusAndTeamLead_Year(ProjectStatus.APPROVED, year); }
	@Override public List<GroupProject> getProjectsByBranch(String branch) { return groupProjectRepo.findByStatusAndTeamLead_Branch(ProjectStatus.APPROVED, branch); }
	@Override public List<GroupProject> getProjectsByBranchAndYear(String branch, Integer year) { return groupProjectRepo.findByStatusAndTeamLead_BranchAndTeamLead_Year(ProjectStatus.APPROVED, branch, year); }
	@Override public List<GroupProject> getProjectsByid(Long id) { return groupProjectRepo.findByTeamLead_StudentId(id).stream().filter(project -> project.getStatus() == ProjectStatus.APPROVED).collect(Collectors.toList()); }

	public List<GroupProject> getPendingGroupProjects() { return groupProjectRepo.findReviewQueue(currentReviewer.getCurrentReviewer().getReviewerId()); }

	public List<GroupProject> getRecommendedGroupProjects(String choice1, String choice2, String choice3) {
        Integer reviewerId = currentReviewer.getCurrentReviewer().getReviewerId();
        List<String> choices = Arrays.asList(choice1, choice2, choice3).stream()
                .filter(choice -> choice != null && !choice.isBlank()).toList();
        return groupProjectRepo.findReviewQueue(reviewerId).stream()
                .filter(p -> reviewerId.equals(p.getAssignedReviewerId()) || choices.contains(p.getChoice()))
                .toList();
	}

	public String deleteProjectsById(int projectId) {
		GroupProject p = groupProjectRepo.findById(projectId).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
		long currentUserId = currentUser.getCurrentStudent().getStudentId();
		if (!p.getTeamLead().getStudentId().equals(currentUserId)) throw new ForbiddenException("Not authorized");
		groupProjectRepo.delete(p);
		return "Project Deleted Sucessfully";
	}
	
	@Override
	public List<GroupProject> getMyPendingProjects() {
	    Long studentId = currentUser.getCurrentStudent().getStudentId();
	    return groupProjectRepo.findByTeamLead_StudentId(studentId)
	            .stream()
	            .filter(project -> project.getStatus() == ProjectStatus.PENDING_REVIEW || project.getStatus() == ProjectStatus.RESUBMIT)
	            .collect(Collectors.toList());
	}
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public String resubmitProject(Integer id, com.klu.dto.ProjectResubmitDto request) {
        GroupProject project = groupProjectRepo.findLockedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!project.getTeamLead().getStudentId().equals(currentUser.getCurrentStudent().getStudentId())) {
            throw new ForbiddenException("Only the project owner can resubmit this project");
        }
        if (project.getStatus() != ProjectStatus.RESUBMIT || project.getAssignedReviewerId() == null) {
            throw new com.klu.exception.ConflictException("This project is not awaiting resubmission");
        }
        submissionGuard.checkRevisionUrl(project.getTeamLead().getStudentId(),
                project.getGithubUrl(), request.getGithubUrl());
        project.setProject_name(request.getProjectName());
        project.setDescription(request.getDescription());
        project.setGithubUrl(request.getGithubUrl());
        project.setLiveUrl(request.getLiveUrl());
        project.setChoice(request.getChoice());
        project.setTech1(request.getTech1());
        project.setTech2(request.getTech2());
        project.setTech3(request.getTech3());
        project.setResubmittedAt(LocalDateTime.now());
        project.setStatus(ProjectStatus.PENDING_REVIEW);
        groupProjectRepo.save(project);
        return "Project resubmitted to the same reviewer successfully";
    }

}
