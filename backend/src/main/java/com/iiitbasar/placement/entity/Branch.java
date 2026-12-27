package com.iiitbasar.placement.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A standard branch, such as CSE. The rows come from migration 004 and are only read here. */
@Entity
@Table(name = "branches")
public class Branch {

    @Id
    @Column(length = 20)
    private String code;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    protected Branch() {
    }

    public Branch(String code, String name) {
        this.code = code;
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }
}
