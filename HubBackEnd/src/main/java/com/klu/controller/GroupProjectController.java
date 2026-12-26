package com.klu.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klu.exception.ForbiddenException;
import com.klu.dto.GroupProjectSubmitDto;
import com.klu.model.GroupProject;
import com.klu.model.SubmissionMetadata;
import com.klu.model.Student;
import com.klu.service.CurrentUserService;
import com.klu.service.implementation.GroupProjectImple;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/groupProject")
public class GroupProjectController {

    @Autowired
    GroupProjectImple groupProjectService;
    
    @Autowired
    CurrentUserService currentUser;

    @PostMapping("/submit/{teamLeadId}")
    public String submitGroupProject(@Valid @RequestBody GroupProjectSubmitDto request, @PathVariable Long teamLeadId) {
        if (!teamLeadId.equals(currentUser.getCurrentStudent().getStudentId())) {
            throw new ForbiddenException("Not authorized");
        }
        GroupProject p = new GroupProject();
        p.setProject_name(request.getProject_name());
        p.setDescription(request.getDescription());
        p.setSubmission(SubmissionMetadata.from(request.getSubmissionKey(), request));
        p.setGithubUrl(request.getGithubUrl());
        p.setLiveUrl(request.getLiveUrl());
        p.setChoice(request.getChoice());
        p.setTech1(request.getTech1());
        p.setTech2(request.getTech2());
        p.setTech3(request.getTech3());
        if (request.getStudentList() != null) {
            p.setStudentList(request.getStudentList().stream().map(member -> {
                Student student = new Student();
                student.setStudentId(member.studentId());
                return student;
            }).toList());
        }
        return groupProjectService.SubmitGroupProject(p, teamLeadId);
    }
    
    @PostMapping("/{projectId}/resubmit")
    public String resubmitProject(@PathVariable Integer projectId,
            @Valid @RequestBody com.klu.dto.ProjectResubmitDto request) {
        return groupProjectService.resubmitProject(projectId, request);
    }

    @GetMapping("/latest")
    public List<GroupProject> getLatestGroupSubmissions() {
        return groupProjectService.getLatestGroupSubmissions();
    }
    @GetMapping("/all")
    public List<GroupProject> getAllProjects() {
        return groupProjectService.getAllProjects();
    }
    @GetMapping("/year/{year}")
    public List<GroupProject> getProjectsByYear(@PathVariable Integer year) {
        return groupProjectService.getProjectsByYear(year);
    }
    @GetMapping("/branch/{branch}")
    public List<GroupProject> getProjectsByBranch(@PathVariable String branch) {
        return groupProjectService.getProjectsByBranch(branch);
    }
    @GetMapping("/branch/{branch}/year/{year}")
    public List<GroupProject> getProjectsByBranchAndYear(@PathVariable String branch,@PathVariable Integer year) {
        return groupProjectService.getProjectsByBranchAndYear(branch, year);
    }
    @GetMapping("/student/{id}")
    public List<GroupProject> getProjectsById(@PathVariable long id) {
        return groupProjectService.getProjectsByid(id);
    }
    
    @DeleteMapping("/deleteProject/{projectId}")
    public  String deleteProject(@PathVariable int projectId) {
    	return groupProjectService.deleteProjectsById(projectId);
    }
    
    @GetMapping("/my-pending")
    public List<GroupProject> getMyPendingProjects() {
        return groupProjectService.getMyPendingProjects();
    }
}