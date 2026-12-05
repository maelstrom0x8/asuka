package com.iohaus.asuka.excavation;

public record CalibratedInterval(long earliest, long latest, double probability) {

    public CalibratedInterval {
        if (earliest > latest) {
            throw new IllegalArgumentException("earliest (" + earliest + ") must not exceed latest (" + latest + ")");
        }
        if (!Double.isFinite(probability) || probability <= 0.0 || probability > 1.0) {
            throw new IllegalArgumentException("probability must be in (0, 1], got " + probability);
        }
    }
}
