package com.iohaus.asuka.engine;

public record PrecedenceEdge(String fromContextId, String toContextId) implements Comparable<PrecedenceEdge> {

    public PrecedenceEdge {
        if (fromContextId == null || fromContextId.isBlank()) {
            throw new IllegalArgumentException("fromContextId must not be blank");
        }
        if (toContextId == null || toContextId.isBlank()) {
            throw new IllegalArgumentException("toContextId must not be blank");
        }
        if (fromContextId.equals(toContextId)) {
            throw new IllegalArgumentException("Self-loop precedence edge is invalid: " + fromContextId);
        }
    }

    @Override
    public int compareTo(PrecedenceEdge other) {
        int cmp = fromContextId.compareTo(other.fromContextId);
        return cmp != 0 ? cmp : toContextId.compareTo(other.toContextId);
    }
}
