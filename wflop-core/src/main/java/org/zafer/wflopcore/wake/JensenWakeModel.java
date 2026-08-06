package org.zafer.wflopcore.wake;

import org.zafer.wflopmodel.problem.WFLOP;
import org.zafer.wflopmodel.wind.WindProfile;

import java.util.List;

public class JensenWakeModel implements WakeModel {

    // 1. Core Dependencies
    private final WFLOP wflop;

    // 2. Optimization Toggles
    private final boolean useDistanceMatrix;
    private final boolean useIntersectedAreaMatrix;
    private final boolean useSingleWakeIncrementMatrix;

    // 3. Cached Data Structures (ALL 1D Primitive Arrays)
    private final double[] distanceMatrix;
    private final double[] intersectedAreaMatrix;
    private final double[] singleWakeIncrementMatrix;

    // 4. Model Constants (Physical Parameters)
    private final double rotorRadius;
    private final double turbineSurfaceArea;
    private final double inverseTurbineSurfaceArea;
    private final double entrainmentConstant;

    // 5. Dimensionality and Grid
    private final int dimension;
    private final double gridWidth;
    private final int angleCount;
    private final int cellCount;

    // 6. Pre-calculated Strides for 1D Flattening
    // Layout: [turbine][angle][upwind]
    private final int strideMatrix_Angle;   // cellCount
    private final int strideMatrix_Turbine; // angleCount * cellCount

    // Layout: [turbine][angle][upwind][X/Y]
    private final int strideDist_Angle;   // cellCount * 2
    private final int strideDist_Turbine; // angleCount * cellCount * 2

    public JensenWakeModel(WFLOP wflop, WakeOptimization optimization) {
        this.wflop = wflop;

        this.useDistanceMatrix = optimization.useDistanceMatrix();
        this.useIntersectedAreaMatrix = optimization.useIntersectionMatrix();
        this.useSingleWakeIncrementMatrix = optimization.useSingleWakeIncrementMatrix();

        this.rotorRadius = wflop.getRotorRadius();
        this.turbineSurfaceArea = Math.PI * rotorRadius * rotorRadius;
        this.inverseTurbineSurfaceArea = 1.0 / turbineSurfaceArea;
        this.entrainmentConstant = wflop.getEntrainmentConstant();

        this.dimension = wflop.getDimension();
        this.gridWidth = wflop.getGridWidth();

        this.cellCount = wflop.getCellCount();
        this.angleCount = WindProfile.getAngleCount();

        // 1. Compute Permuted Strides (upwind is inner/contiguous)
        this.strideMatrix_Angle = cellCount;
        this.strideMatrix_Turbine = angleCount * cellCount;

        this.strideDist_Angle = cellCount * 2;
        this.strideDist_Turbine = angleCount * cellCount * 2;

        // 2. Initialize 1D Precomputed Caches
        this.distanceMatrix = useDistanceMatrix
            ? initializeDistanceMatrix()
            : null;

        this.intersectedAreaMatrix = useIntersectedAreaMatrix
            ? initializeIntersectedAreaMatrix()
            : null;

        this.singleWakeIncrementMatrix = useSingleWakeIncrementMatrix
            ? initializeSingleWakeIncrementMatrix()
            : null;
    }

    public double calculateEffectiveSpeed(
        int turbine,
        List<Integer> turbines,
        WindProfile windProfile
    ) {
        double baseSpeed = windProfile.getSpeed();
        int windIdx = windProfile.getIndex();
        int angle = windProfile.getAngle();

        // Hoist base offsets for (turbine, windIdx) outside the loop
        int baseOffsetMatrix = (turbine * strideMatrix_Turbine) + (windIdx * strideMatrix_Angle);
        int baseOffsetDist = (turbine * strideDist_Turbine) + (windIdx * strideDist_Angle);

        double sum = 0;
        int turbineCount = turbines.size();

        for (int i = 0; i < turbineCount; i++) {
            int upwind = turbines.get(i);
            double increment;

            if (useSingleWakeIncrementMatrix && singleWakeIncrementMatrix != null) {
                // Fetch directly from 1D precomputed increment matrix
                int index = baseOffsetMatrix + upwind;
                increment = singleWakeIncrementMatrix[index];
            } else {
                // Evaluate distances (Cache vs On-the-fly)
                double rotatedX, rotatedY;
                if (useDistanceMatrix && distanceMatrix != null) {
                    int distIdx = baseOffsetDist + (upwind * 2);
                    rotatedX = distanceMatrix[distIdx];     // indX
                    rotatedY = distanceMatrix[distIdx + 1]; // indY
                } else {
                    double[] dist = computeRotatedDistance(turbine, upwind, angle);
                    rotatedX = dist[0];
                    rotatedY = dist[1];
                }

                if (rotatedY <= 0) continue;

                // Evaluate intersected area (Cache vs On-the-fly)
                double overlap;
                if (useIntersectedAreaMatrix && intersectedAreaMatrix != null) {
                    int areaIdx = baseOffsetMatrix + upwind;
                    overlap = intersectedAreaMatrix[areaIdx];
                } else {
                    overlap = computeIntersectedArea(rotatedX, rotatedY);
                }

                double single = calculateSingleWakeSpeed(rotatedY, baseSpeed);
                double ratio = 1.0 - single / baseSpeed;
                increment = ratio * ratio * (overlap * inverseTurbineSurfaceArea);
            }

            sum += increment;
        }

        if (sum == 0) return baseSpeed;

        return baseSpeed * (1.0 - Math.sqrt(sum));
    }

    private double calculateSingleWakeSpeed(double yDist, double baseSpeed) {
        double wakeRadius = rotorRadius + entrainmentConstant * yDist;
        double ratio = rotorRadius / wakeRadius;
        return baseSpeed * (1.0 - ratio * ratio * 2.0 / 3.0);
    }

    private double[] initializeDistanceMatrix() {
        List<WindProfile> windProfiles = wflop.getWindProfiles();
        double[] matrix = new double[cellCount * angleCount * cellCount * 2];

        for (int i = 0; i < cellCount; i++) {              // turbine
            int iOffset = i * strideDist_Turbine;
            for (WindProfile windProfile : windProfiles) { // angle
                int kOffset = iOffset + (windProfile.getIndex() * strideDist_Angle);
                for (int j = 0; j < cellCount; j++) {     // upwind (contiguous storage)
                    double[] distances = computeRotatedDistance(i, j, windProfile.getAngle());
                    int idx = kOffset + (j * 2);

                    matrix[idx]     = distances[0]; // X coordinate
                    matrix[idx + 1] = distances[1]; // Y coordinate
                }
            }
        }
        return matrix;
    }

    private double[] initializeIntersectedAreaMatrix() {
        List<WindProfile> windProfiles = wflop.getWindProfiles();
        double[] matrix = new double[cellCount * angleCount * cellCount];

        for (int i = 0; i < cellCount; i++) {              // turbine
            int iOffset = i * strideMatrix_Turbine;
            for (WindProfile windProfile : windProfiles) { // angle
                int kOffset = iOffset + (windProfile.getIndex() * strideMatrix_Angle);
                for (int j = 0; j < cellCount; j++) {     // upwind (contiguous storage)
                    double[] dist = computeRotatedDistance(i, j, windProfile.getAngle());
                    matrix[kOffset + j] = computeIntersectedArea(dist[0], dist[1]);
                }
            }
        }
        return matrix;
    }

    private double[] initializeSingleWakeIncrementMatrix() {
        List<WindProfile> windProfiles = wflop.getWindProfiles();
        double[] matrix = new double[cellCount * angleCount * cellCount];

        for (int i = 0; i < cellCount; i++) {              // turbine
            int iOffset = i * strideMatrix_Turbine;
            for (WindProfile windProfile : windProfiles) { // angle
                int kOffset = iOffset + (windProfile.getIndex() * strideMatrix_Angle);
                double baseSpeed = windProfile.getSpeed();
                int angle = windProfile.getAngle();

                for (int j = 0; j < cellCount; j++) {     // upwind (contiguous storage)
                    double rotatedX, rotatedY;
                    if (useDistanceMatrix && distanceMatrix != null) {
                        int distIdx = (i * strideDist_Turbine) + (windProfile.getIndex() * strideDist_Angle) + (j * 2);
                        rotatedX = distanceMatrix[distIdx];
                        rotatedY = distanceMatrix[distIdx + 1];
                    } else {
                        double[] dist = computeRotatedDistance(i, j, angle);
                        rotatedX = dist[0];
                        rotatedY = dist[1];
                    }

                    if (rotatedY <= 0) {
                        matrix[kOffset + j] = 0.0;
                        continue;
                    }

                    double overlap;
                    if (useIntersectedAreaMatrix && intersectedAreaMatrix != null) {
                        overlap = intersectedAreaMatrix[kOffset + j];
                    } else {
                        overlap = computeIntersectedArea(rotatedX, rotatedY);
                    }

                    double single = calculateSingleWakeSpeed(rotatedY, baseSpeed);
                    double ratio = 1.0 - single / baseSpeed;
                    matrix[kOffset + j] = ratio * ratio * (overlap * inverseTurbineSurfaceArea);
                }
            }
        }
        return matrix;
    }

    private double[] computeRotatedDistance(int from, int to, int angle) {
        double x1 = (from % dimension + 0.5) * gridWidth;
        double y1 = ((double) from / dimension + 0.5) * gridWidth;
        double x2 = (to % dimension + 0.5) * gridWidth;
        double y2 = ((double) to / dimension + 0.5) * gridWidth;

        double dx = x2 - x1;
        double dy = y2 - y1;

        double rad = Math.toRadians(angle);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        return new double[]{
            dx * cos - dy * sin,
            dx * sin + dy * cos
        };
    }

    private double computeIntersectedArea(double dx, double dy) {
        double wakeRadius = rotorRadius + entrainmentConstant * dy;
        double centerDist = Math.abs(dx);

        if (centerDist <= Math.abs(wakeRadius - rotorRadius)) {
            return Math.PI * rotorRadius * rotorRadius;
        } else if (centerDist < Math.sqrt(wakeRadius * wakeRadius - rotorRadius * rotorRadius)) {
            return calculateS2(wakeRadius, rotorRadius, centerDist);
        } else if (centerDist < wakeRadius + rotorRadius) {
            return calculateS1(wakeRadius, rotorRadius, centerDist);
        } else {
            return 0;
        }
    }

    private double calculateS1(double R, double r, double dx) {
        double beta = Math.acos((R * R + dx * dx - r * r) / (2 * R * dx));
        double gamma = Math.acos((r * r + dx * dx - R * R) / (2 * r * dx));
        return R * R * beta + r * r * gamma - R * dx * Math.sin(beta);
    }

    private double calculateS2(double R, double r, double dx) {
        double beta = Math.acos((R * R + dx * dx - r * r) / (2 * R * dx));
        double gamma = Math.acos((r * r + dx * dx - R * R) / (2 * r * dx));
        return Math.PI * r * r - (Math.PI - gamma) * r * r + R * dx * Math.sin(beta) - beta * R * R;
    }
}
