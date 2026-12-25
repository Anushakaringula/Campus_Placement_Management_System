package com.iiitbasar.placement.dto;

public record CompanyResponse(
    Long id,
    String representativeName,
    String loginEmail,
    String companyName,
    String website,
    String industry,
    String location,
    String contactPerson,
    String contactEmail
) {
}
