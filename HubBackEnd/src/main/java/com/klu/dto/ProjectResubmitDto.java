package com.klu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProjectResubmitDto {
    @NotBlank @Size(max = 255)
    private String projectName;
    @NotBlank
    private String description;
    @NotBlank @Size(max = 100)
    @Pattern(regexp = "^(https://)?(www\\.)?github\\.com/.*$", message = "Must be a valid GitHub URL")
    private String githubUrl;
    @Size(max = 255)
    @Pattern(regexp = "^(https?://[^\\s]+)?$", message = "Live URL must start with http:// or https://")
    private String liveUrl;
    @NotBlank @Size(max = 255)
    private String choice;
    @Size(max = 255) private String tech1;
    @Size(max = 255) private String tech2;
    @Size(max = 255) private String tech3;
}
