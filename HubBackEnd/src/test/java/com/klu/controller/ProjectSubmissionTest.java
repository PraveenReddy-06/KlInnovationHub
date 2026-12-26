package com.klu.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.klu.mail.UserSignUp;
import com.klu.mail.UserSignUpRepository;
import com.klu.model.Project;
import com.klu.model.ProjectStatus;
import com.klu.model.Reviewer;
import com.klu.service.implementation.ProjectImple;
import com.klu.model.Student;
import com.klu.repository.*;
import com.klu.security.CustomUserDetailsService;
import com.klu.security.JwtService;
import com.klu.service.CurrentUserService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProjectSubmissionTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired TransactionTemplate transactions;
    @Autowired ProjectImple solo;
    @Autowired ObjectMapper json;
    @Autowired StudentRepo students;
    @Autowired ProjectRepo projects;
    @Autowired GroupProjectRepo groups;
    @Autowired NotificationRepo notifications;
    @Autowired ReviewerRepo reviewers;
    @Autowired UserSignUpRepository accounts;
    @Autowired CustomUserDetailsService userDetails;
    @Autowired JwtService jwt;
    @MockitoBean JavaMailSender mail;
    @MockitoSpyBean CurrentUserService currentUser;

    private Student owner;
    private Student member;
    private String token;
    private String category;
    private Integer reviewerId;
    private static final String URL = "https://github.com/example/SQL-Preparation";

    @BeforeEach
    void fixtures() {
        owner = student();
        member = student();
        account(owner.getStudentEmail(), "ROLE_STUDENT");
        var principal = userDetails.loadUserByUsername(owner.getStudentEmail());
        token = "Bearer " + jwt.generateToken(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()));
        category = "web-" + owner.getStudentId();
        Reviewer reviewer = new Reviewer();
        reviewer.setUser(account(UUID.randomUUID() + "@example.test", "ROLE_REVIEWER"));
        reviewer.setChoice1(category);
        reviewer.setChoice2(category);
        reviewerId = reviewers.save(reviewer).getReviewerId();
    }

    private Student student() {
        Student s = new Student();
        s.setStudentId(Math.abs(UUID.randomUUID().getMostSignificantBits()));
        s.setStudentEmail(UUID.randomUUID().toString().substring(0, 12) + "@example.test");
        return students.save(s);
    }

    private UserSignUp account(String email, String role) {
        UserSignUp a = new UserSignUp();
        a.setMail(email);
        a.setRole(role);
        a.setVerified(true);
        a.setPassword("fixture");
        return accounts.save(a);
    }

    private Map<String, Object> payload(boolean group) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(group ? "project_name" : "projectName", "SQL Preparation");
        body.put("choice", category);
        body.put("githubUrl", URL);
        if (group) body.put("studentList", List.of(Map.of("studentId", member.getStudentId())));
        return body;
    }

    private int submit(boolean group, Map<String, Object> body) throws Exception {
        String path = group ? "/groupProject/submit/" + owner.getStudentId() : "/project/submit";
        return mvc.perform(post(path).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)))
                .andReturn().getResponse().getStatus();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reviewerInvitationIncludesSubmittedDetailsAndOnlyMatchingReviewers(boolean group) throws Exception {
        Reviewer additionalMatch = new Reviewer();
        additionalMatch.setUser(account(UUID.randomUUID() + "@example.test", "ROLE_REVIEWER"));
        additionalMatch.setChoice3(category);
        reviewers.save(additionalMatch);

        Reviewer unrelated = new Reviewer();
        unrelated.setUser(account(UUID.randomUUID() + "@example.test", "ROLE_REVIEWER"));
        unrelated.setChoice1("unrelated-" + category);
        reviewers.save(unrelated);

        String description = "An interactive SQL study tracker.\nIncludes progress reports and practice exercises.";
        var body = payload(group);
        body.put("description", description);
        body.put("tech1", "  React  ");
        body.put("tech2", "Spring Boot");
        body.put("tech3", "MySQL");
        body.put("submissionKey", UUID.randomUUID());
        assertEquals(200, submit(group, body));
        assertEquals(200, submit(group, body)); // An identical retry must not send another invitation.

        var captured = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, times(2)).send(captured.capture());
        String initialReviewerEmail = reviewers.findById(reviewerId).orElseThrow().getUser().getMail();
        assertEquals(Set.of(initialReviewerEmail, additionalMatch.getUser().getMail()),
                captured.getAllValues().stream().map(message -> message.getTo()[0]).collect(Collectors.toSet()));
        for (SimpleMailMessage message : captured.getAllValues()) {
            assertEquals("New Project to Review - KL Innovation Hub", message.getSubject());
            assertNotNull(message.getText());
            assertTrue(message.getText().contains("Project: SQL Preparation\n"));
            assertTrue(message.getText().contains("Category: " + category + "\n"));
            assertTrue(message.getText().contains("Technologies: React, Spring Boot, MySQL\n"));
            assertTrue(message.getText().contains("Description:\n" + description + "\n\n"));
            assertTrue(message.getText().contains("Please sign in to the KL Innovation Hub reviewer dashboard"));
        }
        assertEquals(1, notifications.findByRecipient(owner).size());
        assertEquals(1, projects.findByStudentStudentId(owner.getStudentId()).size()
                + groups.findByTeamLead_StudentId(owner.getStudentId()).size());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void reviewerInvitationOmitsEmptyTechnologiesAndHandlesMissingDescription(boolean group) throws Exception {
        var body = payload(group);
        body.put("tech1", null);
        body.put("tech2", "   ");
        body.put("tech3", "SQL");
        body.put("description", group ? null : "   ");
        assertEquals(200, submit(group, body));

        var captured = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(captured.capture());
        String text = captured.getValue().getText();
        assertNotNull(text);
        assertTrue(text.contains("Technologies: SQL\n"));
        assertTrue(text.contains("Description:\nNot specified\n"));
    }

    @Test
    void reviewerInvitationHandlesAllMissingTechnologies() throws Exception {
        assertEquals(200, submit(false, payload(false)));
        var captured = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(captured.capture());
        assertNotNull(captured.getValue().getText());
        assertTrue(captured.getValue().getText().contains("Technologies: Not specified\n"));
        assertTrue(captured.getValue().getText().contains("Description:\nNot specified\n"));
    }

    @ParameterizedTest
    @CsvSource({"SSS,false", "GGG,false", "SGS,false", "SSS,true", "GGG,true"})
    void overlappingSubmissionsShareOneCooldown(String kinds, boolean retry) throws Exception {
        // Reproduce the controller read before the service transaction for all requests.
        UUID key = UUID.randomUUID();
        var loaded = new CyclicBarrier(3);
        doAnswer(invocation -> {
            Student cached = (Student) invocation.callRealMethod();
            loaded.await(10, TimeUnit.SECONDS);
            return cached;
        }).when(currentUser).getCurrentStudent();
        var pool = Executors.newFixedThreadPool(3);
        try {
            List<Future<Integer>> calls = new ArrayList<>();
            for (char kind : kinds.toCharArray()) {
                boolean group = kind == 'G';
                var body = payload(group);
                if (retry) body.put("submissionKey", key);
                calls.add(pool.submit(() -> submit(group, body)));
            }
            List<Integer> statuses = new ArrayList<>();
            for (var call : calls) statuses.add(call.get(20, TimeUnit.SECONDS));
            assertEquals(retry ? List.of(200, 200, 200) : List.of(200, 429, 429),
                    statuses.stream().sorted().toList());
            assertOneSubmission();
        } finally {
            pool.shutdownNow();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void retriesDoNotExtendCooldownAndChangedPayloadCannotReuseKey(boolean group) throws Exception {
        var body = payload(group);
        body.put("submissionKey", UUID.randomUUID());
        assertEquals(200, submit(group, body));
        LocalDateTime original = students.lastSubmissionTime(owner.getStudentId());
        assertNotNull(original);
        assertEquals(200, submit(group, body));
        body.put("description", "Changed details");
        assertEquals(409, submit(group, body));
        assertEquals(429, submit(!group, payload(!group)));
        assertEquals(original, students.lastSubmissionTime(owner.getStudentId()));
        assertOneSubmission();

        var metadata = group ? groups.findByTeamLead_StudentId(owner.getStudentId()).get(0).getSubmission()
                : projects.findByStudentStudentId(owner.getStudentId()).get(0).getSubmission();
        assertNotNull(metadata.getSubmittedAt());
        assertEquals("example/sql-preparation", metadata.getActiveRepository());
        assertEquals(body.get("submissionKey").toString(), metadata.getSubmissionKey());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void activeRepositoryIsUniqueAcrossBothFormsButOtherProjectsRemainAllowed(boolean group) throws Exception {
        assertEquals(200, submit(group, payload(group)));
        expireCooldown();
        for (boolean form : List.of(group, !group)) {
            var duplicate = payload(form);
            duplicate.put("githubUrl", "https://www.github.com/Example/sql-preparation.git/?ref=test");
            assertEquals(409, submit(form, duplicate));
        }
        assertOneSubmission();
        var different = payload(!group);
        different.put("githubUrl", URL + "-other");
        assertEquals(200, submit(!group, different));
        assertEquals(2, notifications.findByRecipient(owner).size());
        verify(mail, times(2)).send(any(SimpleMailMessage.class));
    }

    @Test
    void missingMemberAndIncorrectLeadCannotConsumeCooldownOrSendMail() throws Exception {
        var group = payload(true);
        assertEquals(403, mvc.perform(post("/groupProject/submit/" + member.getStudentId())
                .header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(group))).andReturn().getResponse().getStatus());
        group.put("studentList", List.of(Map.of("studentId", -1L)));
        assertEquals(404, submit(true, group));
        assertNull(students.lastSubmissionTime(owner.getStudentId()));
        verifyNoInteractions(mail);
        assertEquals(200, submit(true, payload(true)));
        assertOneSubmission();
        assertNull(students.lastSubmissionTime(member.getStudentId()));
        transactions.executeWithoutResult(status -> {
            var saved = groups.findByTeamLead_StudentId(owner.getStudentId()).get(0);
            assertEquals(ProjectStatus.PENDING_REVIEW, saved.getStatus());
            assertEquals(List.of(member.getStudentId()),
                    saved.getStudentList().stream().map(Student::getStudentId).toList());
        });
    }

    @Test
    void rollbackAfterSavingDoesNotNotifyReviewersOrBlockRetry() throws Exception {
        transactions.executeWithoutResult(status -> {
            var project = new Project();
            project.setProjectName("Rollback");
            project.setGithubUrl(URL);
            project.setChoice(category);
            solo.SubmitProject(project, owner.getStudentId());
            verifyNoInteractions(mail);
            status.setRollbackOnly();
        });
        verifyNoInteractions(mail);
        assertTrue(projects.findByStudentStudentId(owner.getStudentId()).isEmpty());
        assertTrue(notifications.findByRecipient(owner).isEmpty());
        assertNull(students.lastSubmissionTime(owner.getStudentId()));
        assertEquals(200, submit(false, payload(false)));
        assertOneSubmission();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rejectionReleasesRepositoryButCooldownStillApplies(boolean group) throws Exception {
        assertEquals(200, submit(group, payload(group)));
        transactions.executeWithoutResult(status -> {
            if (group) {
                groups.findByTeamLead_StudentId(owner.getStudentId()).get(0).setStatus(ProjectStatus.REJECTED);
            } else {
                projects.findByStudentStudentId(owner.getStudentId()).get(0).setStatus(ProjectStatus.REJECTED);
            }
        });
        assertEquals(429, submit(group, payload(group)));
        expireCooldown();
        assertEquals(200, submit(group, payload(group)));
    }

    @Test
    void legacyDuplicatesStayIntactAndDoNotBlockAnotherStudent() throws Exception {
        for (int i = 0; i < 3; i++) {
            Project legacy = new Project();
            legacy.setStudent(owner);
            legacy.setGithubUrl(URL);
            legacy.setStatus(ProjectStatus.PENDING_REVIEW);
            projects.save(legacy);
        }
        assertEquals(409, submit(false, payload(false)));
        assertEquals(3, projects.findByStudentStudentId(owner.getStudentId()).size());
        assertNull(students.lastSubmissionTime(owner.getStudentId()));
        verifyNoInteractions(mail);
        var other = new Project();
        other.setStudent(member);
        other.setGithubUrl(URL);
        assertEquals("Project Submitted Sucessfully", solo.SubmitProject(other, member.getStudentId()));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void revisionPreservesAssignmentTimestampAndCooldownAndUpdatesRepository(boolean group) throws Exception {
        var body = payload(group);
        body.put("submissionKey", UUID.randomUUID());
        assertEquals(200, submit(group, body));
        LocalDateTime cooldown = students.lastSubmissionTime(owner.getStudentId());
        int id = transactions.execute(status -> {
            if (group) {
                var project = groups.findByTeamLead_StudentId(owner.getStudentId()).get(0);
                project.setAssignedReviewerId(reviewerId);
                project.setStatus(ProjectStatus.RESUBMIT);
                return project.getGroupProjectId();
            }
            var project = projects.findByStudentStudentId(owner.getStudentId()).get(0);
            project.setAssignedReviewerId(reviewerId);
            project.setStatus(ProjectStatus.RESUBMIT);
            return project.getProjectId();
        });
        var edit = Map.of("projectName", "Revised project", "githubUrl", URL + "-revised",
                "description", "Updated README", "choice", category);
        String path = (group ? "/groupProject/" : "/project/") + id + "/resubmit";
        assertEquals(200, mvc.perform(post(path).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(edit)))
                .andReturn().getResponse().getStatus());
        // Retrying the original create request must not undo a later edit.
        assertEquals(200, submit(group, body));
        assertOneSubmission();
        assertEquals(cooldown, students.lastSubmissionTime(owner.getStudentId()));
        var saved = group ? groups.findById(id).orElseThrow().getSubmission()
                : projects.findById(id).orElseThrow().getSubmission();
        assertEquals(cooldown, saved.getSubmittedAt());
        assertEquals("example/sql-preparation-revised", saved.getActiveRepository());
        assertEquals(reviewerId, group ? groups.findById(id).orElseThrow().getAssignedReviewerId()
                : projects.findById(id).orElseThrow().getAssignedReviewerId());
    }

    @Test
    void mailFailureDoesNotTurnCommittedSubmissionIntoAnError() throws Exception {
        doThrow(new org.springframework.mail.MailSendException("Test failure"))
                .when(mail).send(any(SimpleMailMessage.class));
        assertEquals(200, submit(false, payload(false)));
        assertEquals(429, submit(false, payload(false)));
        assertOneSubmission();
    }

    private void expireCooldown() {
        sql.update("update student set last_project_submission_at = ? where student_id = ?",
                LocalDateTime.now().minusHours(4), owner.getStudentId());
    }

    private void assertOneSubmission() {
        assertEquals(1, projects.findByStudentStudentId(owner.getStudentId()).size()
                + groups.findByTeamLead_StudentId(owner.getStudentId()).size());
        assertEquals(1, notifications.findByRecipient(owner).size());
        verify(mail, times(1)).send(any(SimpleMailMessage.class));
    }
}
