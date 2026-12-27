package com.iiitbasar.placement.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One uploaded version. Only `defaultResume` ever changes: a new file is always a new version. */
@Entity
@Table(name = "resumes")
public class Resume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(nullable = false, updatable = false)
    private Integer version;

    @Column(name = "file_name", nullable = false, updatable = false, length = 150)
    private String fileName;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(nullable = false, updatable = false, columnDefinition = "bpchar(64)")
    private String sha256;

    @Column(name = "storage_key", nullable = false, updatable = false, length = 100)
    private String storageKey;

    /** The database allows one for each student. */
    @Column(name = "is_default", nullable = false)
    private boolean defaultResume;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private LocalDateTime uploadedAt;

    protected Resume() {
    }

    public Resume(
            Student student,
            String fileName,
            long sizeBytes,
            String sha256,
            String storageKey,
            boolean defaultResume,
            LocalDateTime uploadedAt) {

        this.student = student;
        this.version = student.nextResumeVersion();
        this.fileName = fileName;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.storageKey = storageKey;
        this.defaultResume = defaultResume;
        this.uploadedAt = uploadedAt;
    }

    public Long getId() {
        return id;
    }

    public Student getStudent() {
        return student;
    }

    public Integer getVersion() {
        return version;
    }

    public String getFileName() {
        return fileName;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public boolean isDefaultResume() {
        return defaultResume;
    }
}
