package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** The student's complete list of skills. It replaces the saved one. */
public record SkillsRequest(

    @NotNull(message = "Send a list of skills")
    @Size(max = 30, message = "Add at most 30 skills")
    List<@NotBlank(message = "A skill cannot be empty")
         @Size(max = 50, message = "A skill must be 50 characters or fewer") String> skills

) {
}
