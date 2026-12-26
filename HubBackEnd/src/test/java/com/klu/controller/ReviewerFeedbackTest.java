package com.klu.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.klu.mail.UserSignUp;
import com.klu.mail.UserSignUpRepository;
import com.klu.model.Reviewer;
import com.klu.repository.ReviewerFeedbackRepo;
import com.klu.repository.ReviewerRepo;
import com.klu.security.CustomUserDetailsService;
import com.klu.security.JwtService;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewerFeedbackTest {

    private static final String PUBLIC_PATH = "/public/reviewer-feedback";
    private static final String OWN_PATH = "/reviewer/feedback/me";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private UserSignUpRepository accounts;
    @Autowired private ReviewerRepo reviewers;
    @Autowired private ReviewerFeedbackRepo feedback;
    @Autowired private CustomUserDetailsService userDetails;
    @Autowired private JwtService jwt;

    @Test
    void anyoneCanReadPublishedFeedbackAndOnlyReviewersCanWriteTheirOwn() throws Exception {
        String authorEmail = "feedback-author@example.test";
        String author = account(authorEmail, "Feedback Author", "ROLE_REVIEWER");
        Reviewer authorProfile = reviewers.findByUserMail(authorEmail).orElseThrow();
        authorProfile.setDesignation("Associate Professor");
        reviewers.save(authorProfile);
        String another = account("feedback-other@example.test", "Second Reviewer", "ROLE_REVIEWER");
        String student = account("feedback-student@example.test", "Student", "ROLE_STUDENT");

        mvc.perform(get(PUBLIC_PATH)).andExpect(status().isOk());
        mvc.perform(get(PUBLIC_PATH).param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(put(OWN_PATH).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Hello\"}"))
                .andExpect(status().is4xxClientError());
        save(student, "Student feedback").andExpect(status().isForbidden());
        save(author, "  ").andExpect(status().isBadRequest());
        save(author, "a".repeat(501)).andExpect(status().isBadRequest());
        mvc.perform(get(OWN_PATH).header("Authorization", author))
                .andExpect(status().isNoContent());

        save(author, "  The project showcase is useful.  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("The project showcase is useful."));
        mvc.perform(get(OWN_PATH).header("Authorization", another))
                .andExpect(status().isNoContent());
        save(another, "The review history is helpful.").andExpect(status().isOk());
        save(author, "Keep the project showcase.").andExpect(status().isOk());

        mvc.perform(get(PUBLIC_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].content", hasItem("The review history is helpful.")))
                .andExpect(jsonPath("$.items[*].content", hasItem("Keep the project showcase.")))
                .andExpect(jsonPath("$.items[*].content", not(hasItem("The project showcase is useful."))))
                .andExpect(jsonPath("$.items[?(@.reviewerName == 'Feedback Author')].content",
                        containsInAnyOrder("Keep the project showcase.")))
                .andExpect(jsonPath("$.items[?(@.reviewerName == 'Feedback Author')].reviewerDesignation",
                        containsInAnyOrder("Associate Professor")))
                .andExpect(jsonPath("$.items[*].email").isEmpty());

        mvc.perform(get(OWN_PATH).header("Authorization", author))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Keep the project showcase."));
        mvc.perform(get(OWN_PATH).header("Authorization", another))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("The review history is helpful."))
                .andExpect(jsonPath("$.reviewerDesignation").doesNotExist());
    }

    @Test
    void simultaneousFirstPostsLeaveOneEntryPerReviewer() throws Exception {
        String email = "feedback-race@example.test";
        String reviewer = account(email, "Concurrent Reviewer", "ROLE_REVIEWER");
        Integer reviewerId = reviewers.findByUserMail(email).orElseThrow().getReviewerId();
        CountDownLatch start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> {
                start.await();
                return save(reviewer, "First draft").andReturn().getResponse().getStatus();
            });
            var second = pool.submit(() -> {
                start.await();
                return save(reviewer, "Second draft").andReturn().getResponse().getStatus();
            });
            start.countDown();
            assertEquals(200, first.get(10, TimeUnit.SECONDS));
            assertEquals(200, second.get(10, TimeUnit.SECONDS));
            assertTrue(feedback.findByReviewerReviewerId(reviewerId).isPresent());
        } finally {
            pool.shutdownNow();
        }
    }

    private String account(String email, String name, String role) {
        UserSignUp account = new UserSignUp();
        account.setMail(email);
        account.setName(name);
        account.setRole(role);
        account.setVerified(true);
        account.setPassword("fixture");
        accounts.save(account);
        if ("ROLE_REVIEWER".equals(role)) {
            Reviewer reviewer = new Reviewer();
            reviewer.setUser(account);
            reviewers.save(reviewer);
        }
        var principal = userDetails.loadUserByUsername(email);
        var authentication = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities());
        return "Bearer " + jwt.generateToken(authentication);
    }

    private ResultActions save(String authorization, String content) throws Exception {
        return mvc.perform(put(OWN_PATH)
                .header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("content", content))));
    }
}
