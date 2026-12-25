package com.iiitbasar.placement.dto;

import jakarta.validation.constraints.*;

/** Sent by the TPO to create a company login together with its profile. */
public record CompanyCreateRequest(

    @NotBlank(message = "Representative name is required")
    @Size(max = 100, message = "Representative name must be 100 characters or fewer")
    String representativeName,

    @NotBlank(message = "Login email is required")
    @Email(message = "Invalid login email address")
    @Size(max = 150, message = "Login email must be 150 characters or fewer")
    String email,

    @NotBlank(message = "Initial password is required")
    @Size(min = 8, max = 64, message = "Password must be 8 to 64 characters")
    String password,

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

    /** Keeps the initial password out of logs. */
    @Override
    public String toString() {
        return "CompanyCreateRequest[companyName=" + companyName + "]";
    }

    public CompanyRequest profile() {
        return new CompanyRequest(
            companyName,
            website,
            industry,
            location,
            contactPerson,
            contactEmail
        );
    }
}
