package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.AnalyticsQuery;
import com.iiitbasar.placement.dto.CompanyAnalytics;
import com.iiitbasar.placement.dto.CsvFile;
import com.iiitbasar.placement.dto.TpoAnalytics;
import com.iiitbasar.placement.entity.Company;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.enums.PlacementStart;
import com.iiitbasar.placement.repository.AnalyticsRepository;
import com.iiitbasar.placement.repository.AnalyticsRepository.Report;
import com.iiitbasar.placement.repository.CompanyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Statistics and reports. REPEATABLE_READ gives all the queries of one request the same snapshot, so
 * the numbers agree with each other even if data changes while they run.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class AnalyticsService {

    private final AnalyticsRepository repository;
    private final CompanyRepository companyRepository;
    private final PolicyGate policyGate;
    private final Clock clock;

    public AnalyticsService(
            AnalyticsRepository repository,
            CompanyRepository companyRepository,
            PolicyGate policyGate,
            Clock clock) {

        this.repository = repository;
        this.companyRepository = companyRepository;
        this.policyGate = policyGate;
        this.clock = clock;
    }

    public TpoAnalytics forTpo(AnalyticsQuery query) {

        Map<String, Object> parameters = parameters(query, query.companyId());

        return new TpoAnalytics(
            (boolean) parameters.get("fromAcceptance"),
            repository.graduationYears(),
            repository.activity(parameters),
            repository.funnel(parameters),
            repository.students(parameters),
            repository.branches(parameters),
            repository.batches(parameters),
            repository.companies(parameters),
            repository.months(parameters),
            repository.drives(parameters)
        );
    }

    /** @param userId from the JWT. It decides whose numbers these are. */
    public CompanyAnalytics forCompany(Long userId, AnalyticsQuery query) {

        Map<String, Object> parameters = parameters(query, ownCompany(userId));

        return new CompanyAnalytics(
            repository.funnel(parameters),
            repository.jobs(parameters),
            repository.rounds(parameters)
        );
    }

    public CsvFile reportForTpo(Report report, AnalyticsQuery query) {
        return write(report, parameters(query, query.companyId()));
    }

    public CsvFile reportForCompany(Long userId, Report report, AnalyticsQuery query) {

        // The same answer as for a report that does not exist.
        if (!report.isForCompanies()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found");
        }

        return write(report, parameters(query, ownCompany(userId)));
    }

    private CsvFile write(Report report, Map<String, Object> parameters) {

        byte[] content = Csv.write(printer -> repository.report(report, parameters, rows -> {
            try {
                int columns = rows.getMetaData().getColumnCount();
                Object[] values = new Object[columns];
                for (int i = 0; i < columns; i++) {
                    values[i] = rows.getMetaData().getColumnLabel(i + 1);
                }
                Csv.row(printer, values);
                int count = 0;
                while (rows.next()) {
                    for (int i = 0; i < columns; i++) {
                        values[i] = rows.getObject(i + 1);
                    }
                    Csv.row(printer, values);
                    count++;
                }
                return count;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }));

        String name = report.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return new CsvFile(name + "-" + LocalDate.now(clock) + ".csv", content);
    }

    /** Everything that the SQL can ask for. The values never become part of the SQL text. */
    private Map<String, Object> parameters(AnalyticsQuery query, Long companyId) {

        PlacementPolicy policy = policyGate.current();
        String branch = TextUtils.trimToNull(query.branch());

        Map<String, Object> parameters = new HashMap<>();
        parameters.put("companyId", companyId);
        parameters.put("jobId", query.jobId());
        parameters.put("branch", branch == null ? null : branch.toUpperCase(Locale.ROOT));
        parameters.put("graduationYear", query.graduationYear());
        parameters.put("from", query.from());
        parameters.put("to", query.to());
        parameters.put("now", LocalDateTime.now(clock));
        parameters.put("fromAcceptance", policy.getPlacementStartsAt() == PlacementStart.OFFER_ACCEPTANCE);
        parameters.put("verificationRequired", policy.isVerificationRequired());
        return parameters;
    }

    private Long ownCompany(Long userId) {
        return companyRepository.findByUser_Id(userId)
                .map(Company::getId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company profile not found"));
    }
}
