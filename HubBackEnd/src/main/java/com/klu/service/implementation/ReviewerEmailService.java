package com.klu.service.implementation;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.klu.model.Reviewer;
import com.klu.repository.ReviewerRepo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReviewerEmailService {
    private static final Logger log = LoggerFactory.getLogger(ReviewerEmailService.class);
    private final ReviewerRepo reviewerRepo;
    private final JavaMailSender sender;
    private final ApplicationEventPublisher events;

    record ReviewInvitation(String email, String name, String projectName, String choice,
                            String technologies, String description) {}

    public void notifyMatchingReviewers(String projectName, String choice, String description,
                                        String... technologies) {
        if (choice == null || choice.isBlank()) return;

        String technologyList = Stream.of(technologies)
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(technology -> !technology.isBlank())
                .collect(Collectors.joining(", "));
        String emailTechnologies = technologyList.isBlank() ? "Not specified" : technologyList;
        String emailDescription = description == null || description.isBlank()
                ? "Not specified" : description;
        for (Reviewer reviewer : reviewerRepo.findByChoice1OrChoice2OrChoice3(choice, choice, choice)) {
            if (reviewer.getUser() == null || reviewer.getUser().getMail() == null) continue;
            events.publishEvent(new ReviewInvitation(reviewer.getUser().getMail(),
                    reviewer.getUser().getName(), projectName, choice, emailTechnologies, emailDescription));
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void sendInvitation(ReviewInvitation invitation) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(invitation.email());
            message.setSubject("New Project to Review - KL Innovation Hub");
            message.setText("Hello " + invitation.name() + ",\n\n" +
                    "A new student project matching one of your selected review categories has been submitted.\n\n" +
                    "Project: " + invitation.projectName() + "\n" +
                    "Category: " + invitation.choice() + "\n" +
                    "Technologies: " + invitation.technologies() + "\n\n" +
                    "Description:\n" + invitation.description() + "\n\n" +
                    "Please sign in to the KL Innovation Hub reviewer dashboard to review it.\n\n— KL Innovation Hub");
            sender.send(message);
        } catch (RuntimeException failure) {
            log.warn("Could not deliver a reviewer invitation ({})", failure.getClass().getSimpleName());
        }
    }
}
