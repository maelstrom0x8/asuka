package com.iohaus.asuka.excavation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record DatedSample(
        String id,
        String findId,
        Optional<String> labCode,
        Optional<String> rawMeasurement,
        Optional<String> calibrationCurve,
        String calibrationMethod,
        double confidenceLevel,
        List<CalibratedInterval> calibratedIntervals,
        long hullEarliest,
        long hullLatest,
        boolean isConservativeHull) {

    public DatedSample {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (findId == null || findId.isBlank()) {
            throw new IllegalArgumentException("findId must not be blank");
        }
        Objects.requireNonNull(labCode, "labCode must not be null");
        Objects.requireNonNull(rawMeasurement, "rawMeasurement must not be null");
        Objects.requireNonNull(calibrationCurve, "calibrationCurve must not be null");
        if (calibrationMethod == null || calibrationMethod.isBlank()) {
            throw new IllegalArgumentException("calibrationMethod must not be blank");
        }
        if (!Double.isFinite(confidenceLevel) || confidenceLevel <= 0.0 || confidenceLevel > 1.0) {
            throw new IllegalArgumentException("confidenceLevel must be in (0, 1], got " + confidenceLevel);
        }
        Objects.requireNonNull(calibratedIntervals, "calibratedIntervals must not be null");
        calibratedIntervals = List.copyOf(calibratedIntervals);
        if (hullEarliest > hullLatest) {
            throw new IllegalArgumentException(
                    "hullEarliest (" + hullEarliest + ") must not exceed hullLatest (" + hullLatest + ")");
        }
        for (CalibratedInterval interval : calibratedIntervals) {
            if (interval.earliest() < hullEarliest || interval.latest() > hullLatest) {
                throw new IllegalArgumentException("calibrated interval outside conservative hull");
            }
        }
    }

    public boolean supportsRawOxCalDate() {
        return labCode.filter(v -> !v.isBlank()).isPresent()
                && rawMeasurement.filter(v -> !v.isBlank()).isPresent();
    }
}
