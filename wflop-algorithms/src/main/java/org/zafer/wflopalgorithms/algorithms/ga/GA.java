package org.zafer.wflopalgorithms.algorithms.ga;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import org.zafer.wflopalgorithms.common.AbstractMetaheuristic;
import org.zafer.wflopalgorithms.common.ga.solution.Individual;
import org.zafer.wflopalgorithms.common.ga.strategy.*;
import org.zafer.wflopcore.power.PowerCalculator;
import org.zafer.wflopcore.wake.DefaultWakeModelProvider;
import org.zafer.wflopcore.wake.WakeOptimization;
import org.zafer.wflopmetaheuristic.Solution;
import org.zafer.wflopmetaheuristic.termination.TerminationConditionConfig;
import org.zafer.wflopmetaheuristic.termination.TerminationConditionFactory;
import org.zafer.wflopmodel.layout.TurbineLayout;

public class GA extends AbstractMetaheuristic {

    private final int populationSize;
    private final double crossoverRate;
    private final double mutationRate;
    private final String selectionStrategy;
    private final String crossoverStrategy;
    private final String mutationStrategy;

    private SelectionStrategy selectionStrategyImpl;
    private CrossoverStrategy crossoverStrategyImpl;
    private MutationStrategy mutationStrategyImpl;

    private List<Individual> population;
    private Individual bestIndividual;

    @JsonCreator
    public GA(
        @JsonProperty("algorithm") String algorithm,
        @JsonProperty("populationSize") int populationSize,
        @JsonProperty("crossoverRate") double crossoverRate,
        @JsonProperty("mutationRate") double mutationRate,
        @JsonProperty("selectionStrategy") String selectionStrategy,
        @JsonProperty("crossoverStrategy") String crossoverStrategy,
        @JsonProperty("mutationStrategy") String mutationStrategy,
        @JsonProperty("termination") TerminationConditionConfig terminationConfig
    ) {
        super(TerminationConditionFactory.fromConfig(terminationConfig));

        this.populationSize = populationSize;
        this.crossoverRate = crossoverRate;
        this.mutationRate = mutationRate;
        this.selectionStrategy = selectionStrategy != null ? selectionStrategy : "tournament";
        this.crossoverStrategy = crossoverStrategy != null ? crossoverStrategy : "singlepoint";
        this.mutationStrategy = mutationStrategy != null ? mutationStrategy : "randomreplacement";
    }

    @Override
    protected PowerCalculator createPowerCalculator() {
        return new PowerCalculator(
            getProblem(),
            new DefaultWakeModelProvider(),
            WakeOptimization.NONE
        );
    }

    @Override
    protected void init() {
        this.selectionStrategyImpl = createSelectionStrategy();
        this.crossoverStrategyImpl = createCrossoverStrategy();
        this.mutationStrategyImpl = createMutationStrategy();

        initializePopulation();
        evaluatePopulation();

        this.bestIndividual = Collections.max(population, Comparator.comparingDouble(Individual::getFitness));
    }

    @Override
    protected void step() {
        List<Individual> newPopulation = new ArrayList<>();

        while (newPopulation.size() < this.populationSize) {
            Individual parent1 = this.selectionStrategyImpl.select(this.population);
            Individual parent2 = this.selectionStrategyImpl.select(this.population);
            List<Individual> offsprings;

            if (getRandom().nextDouble() < this.crossoverRate) {
                offsprings = this.crossoverStrategyImpl.crossover(parent1, parent2, getProblem());
            } else {
                offsprings = List.of(new Individual(parent1.getList()), new Individual(parent2.getList()));
            }

            Individual offspring1 = offsprings.getFirst();
            Individual offspring2 = offsprings.getLast();

            if (getRandom().nextDouble() < this.mutationRate) {
                offspring1 = this.mutationStrategyImpl.mutate(offspring1, getProblem());
            }

            if (getRandom().nextDouble() < this.mutationRate) {
                offspring2 = this.mutationStrategyImpl.mutate(offspring2, getProblem());
            }

            double fitness1 = computeFitness(offspring1);
            offspring1.setFitness(fitness1);

            double fitness2 = computeFitness(offspring2);
            offspring1.setFitness(fitness2);

            newPopulation.add(offspring1);
            newPopulation.add(offspring2);
        }

        this.population = newPopulation;

        Individual currentBest =
            Collections.max(this.population, Comparator.comparingDouble(Individual::getFitness));

        if (currentBest.getFitness() > this.bestIndividual.getFitness()) {
            this.bestIndividual = currentBest;
        }
    }

    @Override
    protected Solution getBestSolution() {
        return this.bestIndividual;
    }

    private void initializePopulation() {
        this.population = new ArrayList<>();
        int layoutSize = getProblem().getCellCount();
        int turbineCount = getProblem().getNumberOfTurbines();

        for (int i = 0; i < this.populationSize; i++) {
            Set<Integer> indices = new LinkedHashSet<>();
            while (indices.size() < turbineCount) {
                indices.add(getRandom().nextInt(layoutSize));
            }
            Individual individual = new Individual(new ArrayList<>(indices));
            this.population.add(individual);
        }
    }

    private void evaluatePopulation() {
        for (Individual individual : this.population) {
            double fitness = computeFitness(individual);
            individual.setFitness(fitness);
        }
    }

    private double computeFitness(Individual individual) {
        TurbineLayout layout = new TurbineLayout(individual.getList());
        return getPowerCalculator().calculateTotalPower(layout);
    }

    private SelectionStrategy createSelectionStrategy() {
        long seed = getRandom().nextLong();
        int tournamentSize = 3; // Default tournament size
        return switch (selectionStrategy.toLowerCase()) {
            case "tournament" ->
                    new TournamentSelection(tournamentSize, seed);
            default ->
                    new TournamentSelection(tournamentSize, seed);
        };
    }

    private CrossoverStrategy createCrossoverStrategy() {
        long seed = getRandom().nextLong();
        return switch (crossoverStrategy.toLowerCase()) {
            case "singlepoint", "single-point", "single_point" ->
                    new SetBasedCrossoverStrategy(seed);
            default ->
                    new SetBasedCrossoverStrategy(seed);
        };
    }

    private MutationStrategy createMutationStrategy() {
        long seed = getRandom().nextLong();
        return switch (mutationStrategy.toLowerCase()) {
            case "randomreplacement", "random-replacement", "random_replacement" ->
                    new RandomReplacementMutation(seed);
            case "swap" ->
                    new SwapMutation(seed);
            default ->
                    new RandomReplacementMutation(seed);
        };
    }
}
