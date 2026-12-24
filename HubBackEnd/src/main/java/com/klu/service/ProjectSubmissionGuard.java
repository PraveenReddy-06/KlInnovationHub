package com.klu.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.klu.exception.ConflictException;
import com.klu.exception.ResourceNotFoundException;
import com.klu.exception.SubmissionCooldownException;
import com.klu.model.Student;
import com.klu.model.SubmissionMetadata;
import com.klu.repository.GroupProjectRepo;
import com.klu.repository.ProjectRepo;
import com.klu.repository.StudentRepo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ProjectSubmissionGuard {
    private static final Duration COOLDOWN = Duration.ofHours(3);
    private final StudentRepo students;
    private final ProjectRepo projects;
    private final GroupProjectRepo groups;

    /** Empty means an identical request already committed. Never repeat its side effects. */
    public Optional<Student> claim(Long ownerId, String githubUrl, SubmissionMetadata submission, boolean group) {
        // Serialize key lookups for both forms. The controller may already have loaded a
        // stale Student into this request's persistence context, even after taking the lock.
        Student owner = students.findLockedByStudentId(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        String key = submission.getSubmissionKey();
        if (key != null) {
            Optional<String> prior = group ? groups.findSubmissionFingerprint(ownerId, key)
                    : projects.findSubmissionFingerprint(ownerId, key);
            if (prior.isPresent()) {
                if (prior.get().equals(submission.getSubmissionFingerprint())) return Optional.empty();
                throw new ConflictException("This submission key was already used for different project details.");
            }
        }

        LocalDateTime now = LocalDateTime.now();
        if (students.claimSubmission(ownerId, now, now.minus(COOLDOWN)) == 0) {
            LocalDateTime last = students.lastSubmissionTime(ownerId);
            long remaining = COOLDOWN.toMinutes() - Duration.between(last, now).toMinutes();
            throw new SubmissionCooldownException("Please wait " + remaining / 60 + " hour(s) and "
                    + remaining % 60 + " minute(s) before submitting another project.");
        }

        // A conflict or any later failure rolls back the cooldown along with the insert.
        ensureAvailable(ownerId, githubUrl);
        submission.submitted(now, githubUrl);
        return Optional.of(owner);
    }

    public void checkRevisionUrl(Long ownerId, String previousUrl, String githubUrl) {
        if (Objects.equals(SubmissionMetadata.repositoryKey(previousUrl),
                SubmissionMetadata.repositoryKey(githubUrl))) return;
        // Only a changed URL competes with a new submission. Never claim a cooldown for a revision.
        students.findLockedByStudentId(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        ensureAvailable(ownerId, githubUrl);
    }

    private void ensureAvailable(Long ownerId, String githubUrl) {
        String repository = SubmissionMetadata.repositoryKey(githubUrl);
        if (repository == null) throw new IllegalArgumentException("GitHub URL is required");
        // Include pre-migration projects without changing their data or indexing old duplicates.
        boolean exists = Stream.concat(projects.findRepositoryCandidates(ownerId, repository).stream(),
                        groups.findRepositoryCandidates(ownerId, repository).stream())
                .map(SubmissionMetadata::repositoryKey).anyMatch(repository::equals);
        if (exists) {
            throw new ConflictException("You already submitted this GitHub repository. Check your profile for updates.");
        }
    }
}
