package org.zafer.wflopcore.wake;

public enum WakeOptimization {

    NONE,
    DISTANCE_MATRIX,
    INTERSECTION_MATRIX,
    SINGLE_WAKE_INCREMENT_MATRIX,
    ALL;

    public boolean useDistanceMatrix() {
        return this == DISTANCE_MATRIX || this == ALL;
    }

    public boolean useIntersectionMatrix() {
        return this == INTERSECTION_MATRIX || this == ALL;
    }

    public boolean useSingleWakeIncrementMatrix() {
        return this == SINGLE_WAKE_INCREMENT_MATRIX || this == ALL;
    }
}
