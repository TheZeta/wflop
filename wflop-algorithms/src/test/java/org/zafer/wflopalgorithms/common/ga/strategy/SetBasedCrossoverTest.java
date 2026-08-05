package org.zafer.wflopalgorithms.common.ga.strategy;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.provider.Arguments;
import org.zafer.wflopalgorithms.base.AbstractCrossoverTest;

import org.zafer.wflopalgorithms.common.ga.solution.Individual;
import org.zafer.wflopmodel.problem.WFLOP;
import org.zafer.wflopmodel.wind.WindProfile;

public class SetBasedCrossoverTest extends AbstractCrossoverTest {

    private static Stream<Arguments> crossoverScenarios() {
        return Stream.of(
            Arguments.of(
                "simple valid crossover",
                createWflop(
                    List.of(
                        new WindProfile(12.0, 0, 0.25),
                        new WindProfile(12.0, 90, 0.25),
                        new WindProfile(12.0, 180, 0.25),
                        new WindProfile(12.0, 270, 0.25)
                    )
                ),
                new Individual(List.of(2, 5, 10)),
                new Individual(List.of(2, 7, 12)),
                List.of(
                    new OffspringPair(List.of(2, 5, 10), List.of(2, 7, 12)),
                    new OffspringPair(List.of(2, 7, 12), List.of(2, 5, 10)),

                    new OffspringPair(List.of(2, 5, 7), List.of(2, 10, 12)),
                    new OffspringPair(List.of(2, 10, 12), List.of(2, 5, 7)),

                    new OffspringPair(List.of(2, 5, 12), List.of(2, 7, 10)),
                    new OffspringPair(List.of(2, 7, 10), List.of(2, 5, 12))
                )
            )
        );
    }

    private static WFLOP createWflop(List<WindProfile> windProfiles) {
        return new WFLOP(
            40.0,
            100.0,
            0.9,
            0.8,
            1.225,
            0.1,
            200.0,
            4,
            3,
            windProfiles
        );
    }

    @Override
    protected CrossoverStrategy createCrossoverStrategy() {
        return new SetBasedCrossoverStrategy();
    }
}
