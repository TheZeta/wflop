package org.zafer.wflopalgorithms.algorithms.wdga.strategy;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.provider.Arguments;

import org.zafer.wflopalgorithms.common.ga.solution.Individual;
import org.zafer.wflopalgorithms.common.ga.strategy.CrossoverStrategy;
import org.zafer.wflopalgorithms.base.AbstractCrossoverTest;
import org.zafer.wflopmodel.problem.WFLOP;
import org.zafer.wflopmodel.wind.WindProfile;

class WakeBasedCrossoverTest extends AbstractCrossoverTest {

    private static Stream<Arguments> crossoverScenarios() {
        return Stream.of(
            Arguments.of(
                "single wind profile",
                createWflop(
                    List.of(
                        new WindProfile(5.8, 180, 1.0)
                    )
                ),
                new Individual(List.of(0, 1, 14, 15)),  /* Parent 1 */
                new Individual(List.of(2, 3, 12, 13)),  /* Parent 2 */
                List.of(
                    new OffspringPair(List.of(0, 1, 2, 3), List.of(12, 13, 14, 15))
                )
            ),
            Arguments.of(
                "uniform wind profiles",
                createWflop(
                    List.of(
                        new WindProfile(12.0, 0, 0.5),
                        new WindProfile(12.0, 180, 0.5)
                    )
                ),
                new Individual(List.of(0, 1, 14, 15)),  /* Parent 1 */
                new Individual(List.of(2, 3, 12, 13)),  /* Parent 2 */
                List.of(
                    new OffspringPair(List.of(0, 1, 2, 3), List.of(12, 13, 14, 15)),
                    new OffspringPair(List.of(12, 13, 14, 15), List.of(0, 1, 2, 3))
                )
            ),
            Arguments.of(
                "turbine on division border",
                createWflop(
                    List.of(
                        new WindProfile(12.0, 315, 1.0)
                    )
                ),
                new Individual(List.of(0, 1, 9, 12)),   /* Parent 1 */
                new Individual(List.of(3, 4, 5, 6)),    /* Parent 2 */
                List.of(
                    new OffspringPair(List.of(4, 5, 9, 12), List.of(0, 1, 3, 6))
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
            4,
            windProfiles
        );
    }

    @Override
    protected CrossoverStrategy createCrossoverStrategy() {
        return new WakeBasedCrossoverStrategy();
    }
}
