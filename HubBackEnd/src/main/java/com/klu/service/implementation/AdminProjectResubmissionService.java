package com.klu.service.implementation;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.klu.dto.AdminProjectResubmissionDto;
import com.klu.model.ProjectStatus;
import com.klu.repository.GroupProjectRepo;
import com.klu.repository.ProjectRepo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminProjectResubmissionService {
    private final ProjectRepo projects;
    private final GroupProjectRepo groupProjects;

    @Transactional(readOnly = true)
    public List<AdminProjectResubmissionDto> getActiveResubmissions() {
        // Show only active revision cycles, with the latest stage change first.
        return Stream.concat(projects.findActiveResubmissions().stream(),
                        groupProjects.findActiveResubmissions().stream())
                .sorted(Comparator.comparing(this::latestStageDate,
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(AdminProjectResubmissionDto::type)
                        .thenComparing(AdminProjectResubmissionDto::projectId))
                .toList();
    }

    private LocalDateTime latestStageDate(AdminProjectResubmissionDto project) {
        return project.status() == ProjectStatus.RESUBMIT
                ? project.changesRequestedAt()
                : project.resubmittedAt();
    }
}
