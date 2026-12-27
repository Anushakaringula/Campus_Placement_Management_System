package com.iiitbasar.placement.service;

import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.enums.JobStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditStateTest {

    @Test
    void aCreationKeepsOnlyFieldsWithAValue() {
        AuditState created = AuditState.of("status", JobStatus.DRAFT)
            .with("location", null)
            .with("deadline", LocalDate.of(2027, 1, 15))
            .with("skills", Set.of("SQL", "Java"));

        assertThat(created.comparedTo(null)).isEqualTo(Map.of(
            "status", "DRAFT", "deadline", "2027-01-15", "skills", List.of("Java", "SQL")));
    }

    @Test
    void aChangeKeepsOnlyFieldsThatDiffer() {
        AuditState before = AuditState.of("title", "Tester").with("cgpa", new BigDecimal("8.50"))
            .with("salary", new BigDecimal("900000.00")).with("location", "Pune");
        AuditState after = AuditState.of("title", "Tester").with("cgpa", new BigDecimal("8.5"))
            .with("salary", new BigDecimal("950000")).with("location", null);

        assertThat(before.comparedTo(after))
            .containsOnlyKeys("salary", "location").containsEntry("salary", new BigDecimal("900000"));
        assertThat(after.comparedTo(before))
            .containsOnlyKeys("salary", "location").containsEntry("location", null);
    }

    @Test
    void aHiddenValueShowsOnlyThatItChanged() {
        AuditState before = AuditState.of("status", "A").withHidden("link", "https://one");

        assertThat(AuditState.of("status", "A").withHidden("link", "https://two").comparedTo(before))
            .isEqualTo(Map.of("link", "Hidden"));
        assertThat(AuditState.of("status", "A").withHidden("link", "https://one").comparedTo(before)).isEmpty();
    }

    @Test
    void longTextIsShortenedAfterItIsCompared() {
        AuditState before = AuditState.of("description", "x".repeat(1000) + "a");
        AuditState after = AuditState.of("description", "x".repeat(1000) + "b");

        assertThat(after.comparedTo(before).get("description").toString()).hasSize(301).endsWith("…");
    }

    @ParameterizedTest
    @ValueSource(strings = {"password", "resetToken", "jwtSecret", "JWT"})
    void secretFieldsAreRefused(String field) {
        assertThatThrownBy(() -> AuditState.of(field, "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AuditState.of("a", "x").withHidden(field, "x"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void wholeObjectsAreRefused() {
        assertThatThrownBy(() -> AuditState.of("user", new User())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AuditState.of("users", List.of(new User())))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
