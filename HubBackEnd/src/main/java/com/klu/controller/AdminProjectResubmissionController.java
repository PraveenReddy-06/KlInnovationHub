package com.klu.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klu.dto.AdminProjectResubmissionDto;
import com.klu.service.implementation.AdminProjectResubmissionService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/projects/resubmissions")
@RequiredArgsConstructor
public class AdminProjectResubmissionController {
    private final AdminProjectResubmissionService resubmissions;

    @GetMapping
    public List<AdminProjectResubmissionDto> getActiveResubmissions() {
        return resubmissions.getActiveResubmissions();
    }
}
