package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CompanyCreateRequest;
import com.iiitbasar.placement.dto.CompanyRequest;
import com.iiitbasar.placement.dto.CompanyResponse;
import com.iiitbasar.placement.entity.Company;
import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.repository.CompanyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final UserService userService;
    private final AuditService auditService;

    public CompanyService(
            CompanyRepository companyRepository,
            UserService userService,
            AuditService auditService) {

        this.companyRepository = companyRepository;
        this.userService = userService;
        this.auditService = auditService;
    }

    /**
     * Creates the login and the profile in one transaction. If saving the
     * profile fails, the user row is rolled back too. The audit record names
     * the login but never contains the password.
     */
    @Transactional
    public CompanyResponse createCompany(Long tpoUserId, CompanyCreateRequest request) {

        User user = userService.createAccount(
            request.representativeName().trim(),
            request.email(),
            request.password(),
            Role.COMPANY
        );

        Company company = new Company();

        company.setUser(user);

        updateFields(company, request.profile());

        companyRepository.save(company);

        auditService.recordCreated(
            tpoUserId, AuditAction.COMPANY_CREATED, company.getId(), company.getCompanyName(),
            auditState(company)
                .with("representativeName", user.getName())
                .with("loginEmail", user.getEmail())
        );

        return toCompanyResponse(company);
    }

    /** For the demo accounts. Nobody did it, so there is no audit record. */
    @Transactional
    public void createDemoCompany(User user, CompanyRequest profile) {

        Company company = new Company();

        company.setUser(user);

        updateFields(company, profile);

        companyRepository.save(company);
    }

    @Transactional(readOnly = true)
    public List<CompanyResponse> getAllCompanies() {

        return companyRepository.findAllByOrderByCompanyNameAscIdAsc()
                .stream()
                .map(this::toCompanyResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CompanyResponse getCompany(Long id) {

        Company company = companyRepository.findById(id)
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Company not found"
                    )
                );

        return toCompanyResponse(company);
    }

    @Transactional(readOnly = true)
    public CompanyResponse getProfile(Long userId) {

        return toCompanyResponse(findByUserId(userId));
    }

    @Transactional
    public CompanyResponse updateProfile(
            Long userId,
            CompanyRequest request) {

        Company company = findByUserId(userId);
        AuditState before = auditState(company);

        updateFields(company, request);

        auditService.recordChange(
            userId, AuditAction.COMPANY_UPDATED, company.getId(), company.getCompanyName(),
            before, auditState(company)
        );

        return toCompanyResponse(company);
    }

    /** Also used by JobService to find the company that owns a new job. */
    public Company findByUserId(Long userId) {

        return companyRepository.findByUser_Id(userId)
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Company profile not found"
                    )
                );
    }

    private static AuditState auditState(Company company) {

        return AuditState.of("companyName", company.getCompanyName())
                .with("website", company.getWebsite())
                .with("industry", company.getIndustry())
                .with("location", company.getLocation())
                .with("contactPerson", company.getContactPerson())
                .with("contactEmail", company.getContactEmail());
    }

    private void updateFields(Company company, CompanyRequest request) {

        String contactEmail = TextUtils.trimToNull(request.contactEmail());

        company.setCompanyName(request.companyName().trim());
        company.setWebsite(TextUtils.trimToNull(request.website()));
        company.setIndustry(TextUtils.trimToNull(request.industry()));
        company.setLocation(TextUtils.trimToNull(request.location()));
        company.setContactPerson(TextUtils.trimToNull(request.contactPerson()));
        company.setContactEmail(
            contactEmail == null ? null : contactEmail.toLowerCase(Locale.ROOT)
        );
    }

    private CompanyResponse toCompanyResponse(Company company) {

        return new CompanyResponse(
            company.getId(),
            company.getUser().getName(),
            company.getUser().getEmail(),
            company.getCompanyName(),
            company.getWebsite(),
            company.getIndustry(),
            company.getLocation(),
            company.getContactPerson(),
            company.getContactEmail()
        );
    }
}
