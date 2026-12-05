package com.iohaus.asuka.store;

import java.util.Objects;

public record ExcavationRecord(
        String id,
        String name,
        String siteCode,
        String sourceFormat,
        String license) {

    public ExcavationRecord {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        Objects.requireNonNull(siteCode, "siteCode must not be null");
        Objects.requireNonNull(sourceFormat, "sourceFormat must not be null");
        Objects.requireNonNull(license, "license must not be null");
    }
}
