package org.zafer.wflopalgorithms.algorithms.ho;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.zafer.wflopalgorithms.common.AbstractMetaheuristic;
import org.zafer.wflopcore.power.PowerCalculator;
import org.zafer.wflopmetaheuristic.Solution;
import org.zafer.wflopmetaheuristic.termination.TerminationConditionConfig;
import org.zafer.wflopmetaheuristic.termination.TerminationConditionFactory;
import org.zafer.wflopmodel.layout.TurbineLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Random-key adaptation of Hippopotamus Optimization (HO) to fixed-cardinality WFLOP.
 * Amiri et al., Scientific Reports 14, 5032 (2024), doi:10.1038/s41598-024-54910-3.
 * Update operators follow https://github.com/inimakhan/HO (HO.m and levy.m).
 * Real-valued keys are retained between evaluations; only the fitness is decoded.
 */
public class HO extends AbstractMetaheuristic {
    private static final double BETA = 1.5;
    // Mantegna scale: gamma(2.5)*sin(3*pi/4)/(gamma(1.25)*1.5*2^0.25), raised to 2/3.
    private static final double SIGMA = 0.6965745025576967;
    private static final double EPSILON = 1e-12;

    private final int populationSize;
    private final Integer maxGenerations;
    private RandomKeyDecoder decoder;
    private double[][] population;
    private double[] fitness;
    private LayoutSolution best;
    private double[] dominantKeys;
    private double dominantFitness;
    private long iteration;
    private long evaluations;
    private int dimensions;

    @JsonCreator
    public HO(@JsonProperty("algorithm") String algorithm,
              @JsonProperty("populationSize") int populationSize,
              @JsonProperty("termination") TerminationConditionConfig termination) {
        super(TerminationConditionFactory.fromConfig(validate(termination, populationSize)));
        this.populationSize = populationSize;
        this.maxGenerations = "generation".equals(termination.getType())
                ? termination.getMaxGenerations() : null;
    }

    private static TerminationConditionConfig validate(TerminationConditionConfig config, int n) {
        if (n < 2 || n % 2 != 0) {
            throw new IllegalArgumentException("HO requires an even population size >= 2");
        }
        if (config == null || config.getType() == null) {
            throw new IllegalArgumentException("HO requires a termination configuration");
        }
        switch (config.getType()) {
            case "generation":
                if (config.getMaxGenerations() == null || config.getMaxGenerations() < 1)
                    throw new IllegalArgumentException("maxGenerations must be positive");
                break;
            case "time":
                if (config.getDurationMillis() == null || config.getDurationMillis() < 1)
                    throw new IllegalArgumentException("durationMillis must be positive");
                break;
            default: throw new IllegalArgumentException("Unsupported HO termination type");
        }
        return config;
    }

    @Override
    protected PowerCalculator createPowerCalculator() {
        return new PowerCalculator(getProblem());
    }

    @Override
    protected void init() {
        dimensions = getProblem().getCellCount();
        decoder = new RandomKeyDecoder(dimensions, getProblem().getNumberOfTurbines(), getRandom());
        iteration = 0;
        evaluations = 0;
        best = null;
        dominantKeys = null;
        dominantFitness = Double.NEGATIVE_INFINITY;
        population = new double[populationSize][];
        fitness = new double[populationSize];
        for (int i = 0; i < populationSize; i++) {
            population[i] = randomVector();
            LayoutSolution solution = evaluate(population[i]);
            fitness[i] = solution.getFitness();
            remember(solution);
        }
    }

    @Override
    protected void step() {
        iteration++;
        // MATLAB refreshes its leader at the start of each iteration,
        // retaining the previous leader when the best score only ties.
        int leader = 0;
        for (int i = 1; i < populationSize; i++)
            if (fitness[i] > fitness[leader]) leader = i;
        if (dominantKeys == null || fitness[leader] > dominantFitness) {
            dominantFitness = fitness[leader];
            dominantKeys = population[leader].clone();
        }
        double[] dominant = dominantKeys;
        // The generation schedule is exactly exp(-t / Max_iterations).
        // Time mode substitutes elapsed-budget fraction; local radius still uses t.
        double fraction = maxGenerations != null ? (double) iteration / maxGenerations
                : Math.max(0.0, Math.min(1.0, getProgress()));
        phaseOne(dominant, Math.exp(-fraction));
        phaseTwo();
        phaseThree();
    }

    // Both candidates are generated from the pre-update position, as in HO.m.
    private void phaseOne(double[] dominant, double temperature) {
        Random r = getRandom();
        for (int i = 0; i < populationSize / 2; i++) {
            int i1 = 1 + r.nextInt(2);
            int i2 = 1 + r.nextInt(2);
            int p1 = r.nextInt(2), p2 = r.nextInt(2);
            double[] mean = groupMean();
            double[][] alpha = new double[5][];
            alpha[0] = coefficient(i2, 1 - p1);
            alpha[1] = coefficient(2, -1);
            alpha[2] = randomVector();
            alpha[3] = coefficient(i1, 1 - p2);
            alpha[4] = new double[]{r.nextDouble()};
            double[] a = alpha[r.nextInt(5)], b = alpha[r.nextInt(5)];
            double[] x = population[i];
            double[] male = new double[dimensions], female = new double[dimensions];
            double scale = r.nextDouble();
            for (int j = 0; j < dimensions; j++) {
                // Eq. 3: MATLAB does not clip this candidate.
                male[j] = x[j] + scale * (dominant[j] - i1 * x[j]);
            }
            if (temperature > 0.6) {
                for (int j = 0; j < dimensions; j++)
                    female[j] = x[j] + component(a, j) * (dominant[j] - i2 * mean[j]);
            } else if (r.nextDouble() > 0.5) {
                for (int j = 0; j < dimensions; j++)
                    female[j] = x[j] + component(b, j) * (mean[j] - dominant[j]);
            } else {
                // Shared scalar restart, not independently sampled coordinates.
                double restart = r.nextDouble();
                java.util.Arrays.fill(female, restart);
            }
            accept(i, male);
            accept(i, clip(female));
        }
    }

    private void phaseTwo() {
        Random r = getRandom();
        for (int i = populationSize / 2; i < populationSize; i++) {
            double[] predator = randomVector();
            // Predator is evaluated but is not a replacement candidate or global best.
            double predatorFitness = evaluate(predator).getFitness();
            double b = 2.0 + 2.0 * r.nextDouble();
            double c = 1.0 + 0.5 * r.nextDouble();
            double d = 2.0 + r.nextDouble();
            double angle = -2.0 * Math.PI + 4.0 * Math.PI * r.nextDouble();
            double factor = b / nonzero(c - d * Math.cos(angle));
            boolean betterPredator = predatorFitness > fitness[i];
            double[] candidate = new double[dimensions];
            for (int j = 0; j < dimensions; j++) {
                double distance = Math.abs(predator[j] - population[i][j]);
                double denominator = betterPredator ? distance : 2.0 * distance + r.nextDouble();
                candidate[j] = levy() * predator[j] + factor / nonzero(denominator);
            }
            accept(i, clip(candidate));
        }
    }

    private void phaseThree() {
        Random r = getRandom();
        for (int i = 0; i < populationSize; i++) {
            double[][] choices = {coefficient(2, -1), {r.nextDouble()}, {r.nextGaussian()}};
            double[] delta = choices[r.nextInt(3)];
            double scale = r.nextDouble() / iteration;
            double[] candidate = new double[dimensions];
            for (int j = 0; j < dimensions; j++) {
                // Bounds [0,1] imply lowerLocal = 0 and upperLocal = 1/t.
                candidate[j] = population[i][j] + scale * component(delta, j);
            }
            accept(i, clip(candidate));
        }
    }

    private double[] groupMean() {
        Random r = getRandom();
        int size = 1 + r.nextInt(populationSize);
        int[] indices = new int[populationSize];
        for (int i = 0; i < populationSize; i++) indices[i] = i;
        double[] mean = new double[dimensions];
        for (int k = 0; k < size; k++) {
            int j = k + r.nextInt(populationSize - k);
            int tmp = indices[k]; indices[k] = indices[j]; indices[j] = tmp;
            double[] member = population[indices[k]];
            for (int v = 0; v < dimensions; v++) mean[v] += member[v] / size;
        }
        return mean;
    }

    private double[] randomVector() { return coefficient(1, 0); }

    private double[] coefficient(double scale, double offset) {
        double[] values = new double[dimensions];
        for (int j = 0; j < dimensions; j++) values[j] = scale * getRandom().nextDouble() + offset;
        return values;
    }

    private static double component(double[] coefficient, int j) {
        return coefficient.length == 1 ? coefficient[0] : coefficient[j];
    }

    private double levy() {
        double u = SIGMA * getRandom().nextGaussian();
        double v = Math.abs(getRandom().nextGaussian());
        return 0.05 * u / Math.pow(nonzero(v), 1.0 / BETA);
    }

    private static double nonzero(double value) {
        return Math.abs(value) < EPSILON ? Math.copySign(EPSILON, value) : value;
    }

    private static double[] clip(double[] keys) {
        for (int j = 0; j < keys.length; j++) keys[j] = Math.max(0.0, Math.min(1.0, keys[j]));
        return keys;
    }

    private LayoutSolution evaluate(double[] keys) {
        List<Integer> layout = decoder.decode(keys);
        double power = getPowerCalculator().calculateTotalPower(new TurbineLayout(layout));
        evaluations++;
        if (!Double.isFinite(power)) throw new IllegalStateException("Non-finite WFLOP fitness");
        return new LayoutSolution(layout, power);
    }

    private void accept(int index, double[] candidate) {
        LayoutSolution solution = evaluate(candidate);
        if (solution.getFitness() > fitness[index]) {
            population[index] = candidate;
            fitness[index] = solution.getFitness();
            remember(solution);
        }
    }

    private void remember(LayoutSolution solution) {
        if (best == null || solution.getFitness() > best.getFitness()) best = solution;
    }

    @Override
    protected Solution getBestSolution() { return best; }

    /** Includes initialization, all candidate trials and predator evaluations. */
    public long getEvaluations() { return evaluations; }

    private record LayoutSolution(List<Integer> layout, double fitness) implements Solution {
        private LayoutSolution { layout = List.copyOf(layout); }
        @Override public List<Integer> getList() { return new ArrayList<>(layout); }
        @Override public double getFitness() { return fitness; }
    }
}
