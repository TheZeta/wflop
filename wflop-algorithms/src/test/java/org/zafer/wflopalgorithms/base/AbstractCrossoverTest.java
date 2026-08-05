package org.zafer.wflopalgorithms.base;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import org.zafer.wflopalgorithms.common.ga.solution.Individual;
import org.zafer.wflopalgorithms.common.ga.strategy.CrossoverStrategy;
import org.zafer.wflopmodel.problem.WFLOP;

public abstract class AbstractCrossoverTest {

    @ParameterizedTest(name = "{index} => {0}")
    @MethodSource("crossoverScenarios")
    @DisplayName("Crossover should produce valid hybrid offspring")
    void shouldProduceValidHybridOffspring(
        String scenarioName,
        WFLOP wflop,
        Individual parent1,
        Individual parent2,
        List<OffspringPair> validOffspringPairs
    ) {
        // Given
        CrossoverStrategy sut = createCrossoverStrategy();

        // When
        List<Individual> offsprings = sut.crossover(parent1, parent2, wflop);

        Individual offspring1 = offsprings.getFirst();
        Individual offspring2 = offsprings.getLast();

        List<Integer> offspring1Genes = offspring1.getList();
        List<Integer> offspring2Genes = offspring2.getList();

        // Then
        assertTrue(
            listsMatchValidOffspringPairs(offspring1Genes, offspring2Genes, validOffspringPairs),
            () -> String.format(
                "Scenario [%s] failed!%n" +
                    "Actual Offspring 1: %s%n" +
                    "Actual Offspring 2: %s%n" +
                    "Expected Valid Pairs: %s",
                scenarioName,
                offspring1Genes,
                offspring2Genes,
                validOffspringPairs
            )
        );
    }

    private boolean listsMatchValidOffspringPairs(
        List<Integer> offspring1,
        List<Integer> offspring2,
        List<OffspringPair> validOffspringPairs
    ) {
        for (OffspringPair validOffspringPair : validOffspringPairs) {
            if (listsContainExactSameElements(offspring1, validOffspringPair.offspring1())
            && listsContainExactSameElements(offspring2, validOffspringPair.offspring2())) {
                return true;
            }
        }
        return false;
    }

    private boolean listsContainExactSameElements(List<Integer> list1, List<Integer> list2) {
        return list1.size() == list2.size() && list1.containsAll(list2);
    }

    protected abstract CrossoverStrategy createCrossoverStrategy();

    protected record OffspringPair(List<Integer> offspring1, List<Integer> offspring2) {
        public OffspringPair {}
    }
}
