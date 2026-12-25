package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.*;

/** Company details that a company may change on its own profile. */
public record CompanyRequest(

    @NotBlank(message = "Company name is required")
    @Size(max = 150, message = "Company name must be 150 characters or fewer")
    String companyName,

    @Size(max = 255, message = "Website must be 255 characters or fewer")
    @Pattern(
        regexp = "^https?://\\S+$",
        message = "Website must start with http:// or https://"
    )
    String website,

    @Size(max = 100, message = "Industry must be 100 characters or fewer")
    String industry,

    @Size(max = 150, message = "Location must be 150 characters or fewer")
    String location,

    @Size(max = 100, message = "Contact person must be 100 characters or fewer")
    String contactPerson,

    @Email(message = "Invalid contact email address")
    @Size(max = 150, message = "Contact email must be 150 characters or fewer")
    String contactEmail
) {
}
