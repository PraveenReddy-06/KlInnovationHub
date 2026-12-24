package com.klu.service.implementation;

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

    record ReviewInvitation(String email, String name, String projectName, String choice) {}

    public void notifyMatchingReviewers(String projectName, String choice) {
        if (choice == null || choice.isBlank()) return;
        for (Reviewer reviewer : reviewerRepo.findByChoice1OrChoice2OrChoice3(choice, choice, choice)) {
            if (reviewer.getUser() == null || reviewer.getUser().getMail() == null) continue;
            events.publishEvent(new ReviewInvitation(reviewer.getUser().getMail(),
                    reviewer.getUser().getName(), projectName, choice));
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
                    "Category: " + invitation.choice() + "\n\n" +
                    "Please sign in to the KL Innovation Hub reviewer dashboard to review it.\n\n— KL Innovation Hub");
            sender.send(message);
        } catch (RuntimeException failure) {
            log.warn("Could not deliver a reviewer invitation ({})", failure.getClass().getSimpleName());
        }
    }
}
