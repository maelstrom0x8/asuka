package com.iohaus.asuka.excavation;

public final class TemporalArithmetic {

    private TemporalArithmetic() {
    }

    public static long add(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException e) {
            throw new TemporalArithmeticException("Temporal addition overflow: " + left + " + " + right, e);
        }
    }

    public static long subtract(long left, long right) {
        try {
            return Math.subtractExact(left, right);
        } catch (ArithmeticException e) {
            throw new TemporalArithmeticException("Temporal subtraction overflow: " + left + " - " + right, e);
        }
    }

    public static long negate(long value) {
        try {
            return Math.negateExact(value);
        } catch (ArithmeticException e) {
            throw new TemporalArithmeticException("Temporal negation overflow: -" + value, e);
        }
    }
}
