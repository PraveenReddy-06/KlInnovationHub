package com.klu.service.implementation;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.klu.dto.AdminProjectResubmissionDto;
import com.klu.dto.ProjectResubmitDto;
import com.klu.dto.ReviewFeedbackDto;
import com.klu.exception.ConflictException;
import com.klu.exception.ForbiddenException;
import com.klu.mail.UserSignUp;
import com.klu.mail.UserSignUpRepository;
import com.klu.model.*;
import com.klu.repository.*;
import com.klu.service.CurrentReviewerService;
import com.klu.service.CurrentUserService;

@SpringBootTest
@ActiveProfiles("test")
class ProjectResubmissionTest {
    @Autowired ProjectImple solo;
    @Autowired GroupProjectImple group;
    @Autowired ReviewerReviewImple reviews;
    @Autowired AdminProjectResubmissionService adminResubmissions;
    @Autowired ProjectRepo projects;
    @Autowired GroupProjectRepo groups;
    @Autowired ProjectReviewRepo history;
    @Autowired ActivityRepo activities;
    @Autowired StudentRepo students;
    @Autowired ReviewerRepo reviewers;
    @Autowired UserSignUpRepository users;
    @Autowired jakarta.validation.Validator validator;
    @MockitoBean CurrentUserService currentUser;
    @MockitoBean CurrentReviewerService currentReviewer;
    @MockitoBean JavaMailSender mail;

    Student owner;
    Reviewer faculty;

    @BeforeEach
    void fixtures() {
        owner = new Student();
        owner.setStudentId(Math.abs(UUID.randomUUID().getMostSignificantBits()));
        owner.setStudentEmail("s" + UUID.randomUUID().toString().substring(0, 8) + "@example.test");
        owner.setStudent_name("Test Student");
        owner.setLastProjectSubmissionAt(LocalDateTime.now());
        owner = students.save(owner);
        faculty = reviewer();
        when(currentUser.getCurrentStudent()).thenReturn(owner);
        when(currentReviewer.getCurrentReviewer()).thenReturn(faculty);
    }

    @Test
    void soloRoundTripPreservesOwnerAndReviewerAndPublishesOnlyAfterApproval() {
        Project p = project();
        long publishedBefore = activities.count();
        reviews.requestProjectChanges(p.getProjectId(), feedback());
        assertRevisionEmail("Fixture");
        assertEquals(publishedBefore, activities.count());
        Project waiting = projects.findById(p.getProjectId()).orElseThrow();
        assertEquals(ProjectStatus.RESUBMIT, waiting.getStatus());
        assertEquals(faculty.getReviewerId(), waiting.getAssignedReviewerId());
        assertNotNull(waiting.getChangesRequestedAt());
        assertEquals("Add setup instructions", waiting.getRevisionFeedback());
        assertTrue(solo.getMyPendingProjects().stream().anyMatch(x -> x.getProjectId().equals(p.getProjectId())));
        assertTrue(solo.getAllProjects().stream().noneMatch(x -> x.getProjectId().equals(p.getProjectId())));
        assertThrows(ConflictException.class, () -> reviews.approveProject(p.getProjectId(), null));

        solo.resubmitProject(p.getProjectId(), update());
        Project resubmitted = projects.findById(p.getProjectId()).orElseThrow();
        assertEquals(ProjectStatus.PENDING_REVIEW, resubmitted.getStatus());
        assertEquals(faculty.getReviewerId(), resubmitted.getAssignedReviewerId());
        assertNotNull(resubmitted.getResubmittedAt());
        assertEquals("Updated project", resubmitted.getProjectName());
        assertEquals(owner.getStudentId(), resubmitted.getStudent().getStudentId());
        assertThrows(ConflictException.class, () -> solo.resubmitProject(p.getProjectId(), update()));
        assertTrue(solo.getAllProjects().stream().noneMatch(x -> x.getProjectId().equals(p.getProjectId())));

        Reviewer other = reviewer();
        when(currentReviewer.getCurrentReviewer()).thenReturn(other);
        assertTrue(solo.getPendingProjects().stream().noneMatch(x -> x.getProjectId().equals(p.getProjectId())));
        assertThrows(ForbiddenException.class, () -> reviews.approveProject(p.getProjectId(), null));
        assertThrows(ForbiddenException.class, () -> reviews.rejectProject(p.getProjectId(), feedback()));
        assertThrows(ForbiddenException.class, () -> reviews.requestProjectChanges(p.getProjectId(), feedback()));
        when(currentReviewer.getCurrentReviewer()).thenReturn(faculty);
        // Assignment takes precedence even if the student changed the domain.
        assertTrue(solo.getRecommendedProjects("unrelated", null, null).stream().anyMatch(x -> x.getProjectId().equals(p.getProjectId())));
        reviews.approveProject(p.getProjectId(), null);
        assertEquals(publishedBefore + 1, activities.count());
        assertTrue(solo.getAllProjects().stream().anyMatch(x -> x.getProjectId().equals(p.getProjectId())));
        assertEquals(2, history.findByReviewerOrderByReviewedAtDesc(faculty).size());
    }

    @Test
    void groupAllowsOnlyLeadAndKeepsAssignmentAcrossRepeatedRequests() {
        GroupProject p = new GroupProject();
        p.setTeamLead(owner);
        p.setProject_name("Group fixture");
        p.setGithubUrl("https://github.com/example/group");
        p.setStatus(ProjectStatus.PENDING_REVIEW);
        p = groups.save(p);
        Integer id = p.getGroupProjectId();
        long publishedBefore = activities.count();
        reviews.requestGroupProjectChanges(id, feedback());
        assertRevisionEmail("Group fixture");
        assertEquals(publishedBefore, activities.count());
        assertTrue(group.getMyPendingProjects().stream().anyMatch(x -> x.getGroupProjectId().equals(id)));
        assertTrue(group.getAllProjects().stream().noneMatch(x -> x.getGroupProjectId().equals(id)));
        assertThrows(ConflictException.class, () -> reviews.approveGroupProject(id, null));
        Student outsider = new Student(); outsider.setStudentId(-1L);
        when(currentUser.getCurrentStudent()).thenReturn(outsider);
        assertThrows(ForbiddenException.class, () -> group.resubmitProject(id, update()));
        when(currentUser.getCurrentStudent()).thenReturn(owner);
        group.resubmitProject(id, update());
        assertThrows(ConflictException.class, () -> group.resubmitProject(id, update()));
        Reviewer other = reviewer();
        when(currentReviewer.getCurrentReviewer()).thenReturn(other);
        assertTrue(group.getPendingGroupProjects().stream().noneMatch(x -> x.getGroupProjectId().equals(id)));
        assertThrows(ForbiddenException.class, () -> reviews.approveGroupProject(id, null));
        when(currentReviewer.getCurrentReviewer()).thenReturn(faculty);
        reviews.requestGroupProjectChanges(id, feedback());
        group.resubmitProject(id, update());
        reviews.rejectGroupProject(id, feedback());
        assertEquals(publishedBefore, activities.count());
        assertEquals(ProjectStatus.REJECTED, groups.findById(id).orElseThrow().getStatus());
        assertEquals(3, history.findByReviewerOrderByReviewedAtDesc(faculty).size());
        // All history entries must be removed together when a project is deleted.
        group.deleteProjectsById(id);
        assertTrue(history.findByReviewerOrderByReviewedAtDesc(faculty).isEmpty());
    }

    @Test
    void groupAppearsInCampusBuzzOnlyAfterApproval() {
        GroupProject project = new GroupProject();
        project.setTeamLead(owner);
        project.setProject_name("Unpublished group");
        project.setGithubUrl("https://github.com/example/group");
        project.setStatus(ProjectStatus.PENDING_REVIEW);
        project = groups.save(project);
        long publishedBefore = activities.count();

        reviews.requestGroupProjectChanges(project.getGroupProjectId(), feedback());
        assertEquals(publishedBefore, activities.count());
        group.resubmitProject(project.getGroupProjectId(), update());
        assertEquals(publishedBefore, activities.count());
        reviews.approveGroupProject(project.getGroupProjectId(), null);

        assertEquals(publishedBefore + 1, activities.count());
        assertTrue(activities.findTop15ByOrderByCreatedAtDesc().stream().anyMatch(activity ->
                "GROUP_PROJECT_CREATED".equals(activity.getActivityType())
                && "Updated project".equals(activity.getReferenceName())));
    }

    @Test
    void rejectsMissingFeedbackInvalidStateAndOtherStudents() {
        Project p = project();
        assertThrows(IllegalArgumentException.class, () -> reviews.requestProjectChanges(p.getProjectId(), null));
        ReviewFeedbackDto blank = new ReviewFeedbackDto(); blank.setFeedback("  ");
        assertThrows(IllegalArgumentException.class, () -> reviews.requestProjectChanges(p.getProjectId(), blank));
        blank.setFeedback("x".repeat(251));
        assertThrows(IllegalArgumentException.class, () -> reviews.requestProjectChanges(p.getProjectId(), blank));
        assertThrows(ConflictException.class, () -> solo.resubmitProject(p.getProjectId(), update()));
        reviews.requestProjectChanges(p.getProjectId(), feedback());
        Student outsider = new Student(); outsider.setStudentId(-1L);
        when(currentUser.getCurrentStudent()).thenReturn(outsider);
        assertThrows(ForbiddenException.class, () -> solo.resubmitProject(p.getProjectId(), update()));
        assertEquals(ProjectStatus.RESUBMIT, projects.findById(p.getProjectId()).orElseThrow().getStatus());
        ProjectResubmitDto invalid = update(); invalid.setProjectName(" "); invalid.setGithubUrl("invalid");
        assertFalse(validator.validate(invalid).isEmpty());
    }

    @Test
    void concurrentResubmissionsAllowExactlyOneTransition() throws Exception {
        Project p = project();
        reviews.requestProjectChanges(p.getProjectId(), feedback());
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<Boolean> submit = () -> {
            start.await();
            try {
                solo.resubmitProject(p.getProjectId(), update());
                return true;
            } catch (ConflictException expected) {
                return false;
            }
        };
        try {
            var first = pool.submit(submit);
            var second = pool.submit(submit);
            start.countDown();
            boolean firstSucceeded = first.get(10, java.util.concurrent.TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertNotEquals(firstSucceeded, secondSucceeded);
            assertEquals(ProjectStatus.PENDING_REVIEW, projects.findById(p.getProjectId()).orElseThrow().getStatus());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void adminTracksBothRevisionStagesAndExcludesCompletedAndNewSubmissions() {
        Project firstTime = project();
        Project soloProject = project();
        GroupProject groupProject = new GroupProject();
        groupProject.setTeamLead(owner);
        groupProject.setProject_name("Group revision");
        groupProject.setGithubUrl("https://github.com/example/group-revision");
        groupProject.setStatus(ProjectStatus.PENDING_REVIEW);
        groupProject = groups.save(groupProject);
        Integer soloId = soloProject.getProjectId();
        Integer groupId = groupProject.getGroupProjectId();

        assertTrue(adminRevision("SOLO", firstTime.getProjectId()).isEmpty());
        assertTrue(adminRevision("SOLO", soloId).isEmpty());
        assertTrue(adminRevision("GROUP", groupId).isEmpty());

        reviews.requestProjectChanges(soloId, feedback());
        reviews.requestGroupProjectChanges(groupId, feedback());
        var soloWaiting = adminRevision("SOLO", soloId).orElseThrow();
        var groupWaiting = adminRevision("GROUP", groupId).orElseThrow();
        assertRevisionDetails(soloWaiting, "Fixture", ProjectStatus.RESUBMIT);
        assertRevisionDetails(groupWaiting, "Group revision", ProjectStatus.RESUBMIT);
        assertNull(soloWaiting.resubmittedAt());
        assertNull(groupWaiting.resubmittedAt());
        assertEquals(projects.findById(soloId).orElseThrow().getChangesRequestedAt(), soloWaiting.changesRequestedAt());
        assertEquals(groups.findById(groupId).orElseThrow().getChangesRequestedAt(), groupWaiting.changesRequestedAt());

        solo.resubmitProject(soloId, update());
        var groupUpdate = update();
        groupUpdate.setGithubUrl("https://github.com/example/group-updated");
        group.resubmitProject(groupId, groupUpdate);
        var soloResubmitted = adminRevision("SOLO", soloId).orElseThrow();
        var groupResubmitted = adminRevision("GROUP", groupId).orElseThrow();
        assertRevisionDetails(soloResubmitted, "Updated project", ProjectStatus.PENDING_REVIEW);
        assertRevisionDetails(groupResubmitted, "Updated project", ProjectStatus.PENDING_REVIEW);
        assertNotNull(soloResubmitted.resubmittedAt());
        assertNotNull(groupResubmitted.resubmittedAt());
        assertEquals(projects.findById(soloId).orElseThrow().getResubmittedAt(), soloResubmitted.resubmittedAt());
        assertEquals(groups.findById(groupId).orElseThrow().getResubmittedAt(), groupResubmitted.resubmittedAt());

        // A second request shows the latest waiting stage, not a duplicate history row.
        reviews.requestGroupProjectChanges(groupId, feedback());
        var groupWaitingAgain = adminRevision("GROUP", groupId).orElseThrow();
        assertRevisionDetails(groupWaitingAgain, "Updated project", ProjectStatus.RESUBMIT);
        assertEquals(groupResubmitted.resubmittedAt(), groupWaitingAgain.resubmittedAt());
        var active = adminResubmissions.getActiveResubmissions();
        assertEquals(1, active.stream().filter(row -> row.type().equals("GROUP") && row.projectId().equals(groupId)).count());
        assertTrue(active.indexOf(groupWaitingAgain) < active.indexOf(soloResubmitted));

        group.resubmitProject(groupId, groupUpdate);
        reviews.approveProject(soloId, null);
        reviews.rejectGroupProject(groupId, feedback());
        assertTrue(adminRevision("SOLO", soloId).isEmpty());
        assertTrue(adminRevision("GROUP", groupId).isEmpty());
        assertTrue(adminRevision("SOLO", firstTime.getProjectId()).isEmpty());
        assertEquals(ProjectStatus.APPROVED, projects.findById(soloId).orElseThrow().getStatus());
        assertEquals(ProjectStatus.REJECTED, groups.findById(groupId).orElseThrow().getStatus());
        assertEquals(ProjectStatus.PENDING_REVIEW, projects.findById(firstTime.getProjectId()).orElseThrow().getStatus());
    }

    private java.util.Optional<AdminProjectResubmissionDto> adminRevision(String type, Integer id) {
        return adminResubmissions.getActiveResubmissions().stream()
                .filter(row -> row.type().equals(type) && row.projectId().equals(id))
                .findFirst();
    }

    private void assertRevisionDetails(AdminProjectResubmissionDto row, String name, ProjectStatus status) {
        assertEquals(name, row.projectName());
        assertEquals(status, row.status());
        assertNotNull(row.changesRequestedAt());
        assertEquals("Add setup instructions", row.revisionFeedback());
        assertEquals(owner.getStudentId(), row.studentId());
        assertEquals(owner.getStudent_name(), row.studentName());
        assertEquals(owner.getStudentEmail(), row.studentEmail());
        assertEquals(faculty.getReviewerId(), row.reviewerId());
        assertEquals(faculty.getUser().getName(), row.reviewerName());
        assertEquals(faculty.getUser().getMail(), row.reviewerEmail());
        assertEquals(faculty.getDesignation(), row.reviewerDesignation());
        assertEquals(faculty.getDepartment(), row.reviewerDepartment());
    }

    private Project project() {
        Project p = new Project(); p.setStudent(owner); p.setProjectName("Fixture");
        p.setGithubUrl("https://github.com/example/project"); p.setStatus(ProjectStatus.PENDING_REVIEW);
        return projects.save(p);
    }
    private Reviewer reviewer() {
        UserSignUp user = new UserSignUp(); user.setMail(UUID.randomUUID() + "@example.test");
        user.setName("Dr. Example");
        user = users.save(user);
        Reviewer r = new Reviewer(); r.setUser(user);
        r.setDesignation("Associate Professor");
        r.setDepartment("Computer Science and Engineering");
        return reviewers.save(r);
    }
    private void assertRevisionEmail(String projectName) {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertArrayEquals(new String[]{owner.getStudentEmail()}, message.getTo());
        assertEquals("Project changes requested • KL Innovation Hub", message.getSubject());
        assertTrue(message.getText().contains("Changes were requested for " + projectName + "."));
        assertTrue(message.getText().contains("Reviewer feedback:\nAdd setup instructions"));
        assertTrue(message.getText().contains("Name: " + faculty.getUser().getName() + "\n"));
        assertTrue(message.getText().contains("Email: " + faculty.getUser().getMail() + "\n"));
        assertTrue(message.getText().contains("Designation: " + faculty.getDesignation() + "\n"));
        assertTrue(message.getText().contains("Department: " + faculty.getDepartment() + "\n"));
        assertTrue(message.getText().contains("Open your profile to update and resubmit to the same reviewer."));
    }

    private ReviewFeedbackDto feedback() {
        ReviewFeedbackDto dto = new ReviewFeedbackDto(); dto.setFeedback("Add setup instructions"); return dto;
    }
    private ProjectResubmitDto update() {
        ProjectResubmitDto dto = new ProjectResubmitDto(); dto.setProjectName("Updated project");
        dto.setDescription("Updated setup instructions"); dto.setGithubUrl("https://github.com/example/updated");
        dto.setChoice("New domain"); return dto;
    }
}
