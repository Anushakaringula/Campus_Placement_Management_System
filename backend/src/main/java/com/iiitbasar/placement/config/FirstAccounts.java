package com.iiitbasar.placement.config;

import com.iiitbasar.placement.dto.CompanyRequest;
import com.iiitbasar.placement.enums.Role;
import com.iiitbasar.placement.repository.UserRepository;
import com.iiitbasar.placement.service.CompanyService;
import com.iiitbasar.placement.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the accounts that a new, empty system cannot get in any other way. Everything comes from
 * environment variables and nothing is built in. Without the variables this does nothing.
 *
 * FIRST_TPO_*: only while there is no TPO at all, so it can never add a second one or change a password.
 * DEMO_PASSWORD: a student and a company to show the application with. Their addresses end in .invalid,
 * which cannot exist, so no email is ever sent and "Forgot password" cannot take them over.
 */
@Component
public class FirstAccounts implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAccounts.class);
    private static final int MINIMUM_PASSWORD = 12;

    private final UserRepository userRepository;
    private final UserService userService;
    private final CompanyService companyService;
    private final String tpoName;
    private final String tpoEmail;
    private final String tpoPassword;
    private final String demoPassword;

    public FirstAccounts(
            UserRepository userRepository,
            UserService userService,
            CompanyService companyService,
            @Value("${app.first-tpo.name}") String tpoName,
            @Value("${app.first-tpo.email}") String tpoEmail,
            @Value("${app.first-tpo.password}") String tpoPassword,
            @Value("${app.demo.password}") String demoPassword) {

        this.userRepository = userRepository;
        this.userService = userService;
        this.companyService = companyService;
        this.tpoName = tpoName;
        this.tpoEmail = tpoEmail;
        this.tpoPassword = tpoPassword;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments arguments) {
        createTpo();
        createDemoAccounts();
    }

    private void createTpo() {

        if (tpoEmail.isBlank()) {
            return;
        }
        if (!userRepository.findIdsByRole(Role.TPO).isEmpty()) {
            log.info("FIRST_TPO_EMAIL is ignored, because a placement office account exists. Remove the FIRST_TPO variables");
            return;
        }

        requireLong("FIRST_TPO_PASSWORD", tpoPassword);
        userService.createAccount(tpoName, tpoEmail, tpoPassword, Role.TPO);
        log.warn("The first placement office account was created. Remove the FIRST_TPO variables now");
    }

    private void createDemoAccounts() {

        if (demoPassword.isBlank() || userRepository.existsByEmail("student@demo.invalid")) {
            return;
        }

        requireLong("DEMO_PASSWORD", demoPassword);
        userService.createAccount("Demo Student", "student@demo.invalid", demoPassword, Role.STUDENT);
        companyService.createDemoCompany(
            userService.createAccount("Demo Recruiter", "company@demo.invalid", demoPassword, Role.COMPANY),
            new CompanyRequest("Demo Company", null, "Example data", null, null, null)
        );
        log.info("The demo accounts were created");
    }

    /** Stops the start. A weak password for a public address is worse than a failed deployment. */
    private static void requireLong(String variable, String password) {
        if (password.length() < MINIMUM_PASSWORD) {
            throw new IllegalStateException(variable + " needs at least " + MINIMUM_PASSWORD + " characters");
        }
    }
}
