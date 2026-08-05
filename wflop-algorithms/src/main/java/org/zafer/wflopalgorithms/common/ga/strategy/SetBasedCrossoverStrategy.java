package org.zafer.wflopalgorithms.common.ga.strategy;

import java.util.*;

import org.zafer.wflopalgorithms.common.ga.solution.Individual;
import org.zafer.wflopmodel.problem.WFLOP;

public class SetBasedCrossoverStrategy implements CrossoverStrategy {

    private final Random random;

    public SetBasedCrossoverStrategy() {
        this.random = new Random();
    }

    public SetBasedCrossoverStrategy(long seed) {
        this.random = new Random(seed);
    }

    @Override
    public List<Individual> crossover(Individual parent1, Individual parent2, WFLOP problem) {
        // 1. Convert list2 to a HashSet for O(1) lookups
        Set<Integer> set2 = new HashSet<>(parent2.getList());

        // Collections for common and distinct elements
        List<Integer> common = new ArrayList<>();
        List<Integer> distinct = new ArrayList<>();

        // Track elements from list2 that were NOT matched
        Set<Integer> unmatchedFromList2 = new HashSet<>(set2);

        // 2. Single pass over list1: filter common and list1-unique elements
        for (Integer item : parent1.getList()) {
            if (set2.contains(item)) {
                common.add(item);
                unmatchedFromList2.remove(item); // Mark as matched
            } else {
                distinct.add(item); // Unique to list1
            }
        }

        // 3. Remaining items in set2 are unique to list2
        distinct.addAll(unmatchedFromList2);

        // 4. Shuffle the distinct elements randomly
        Collections.shuffle(distinct, random);

        // 5. Partition distinct elements precisely in half
        int halfSize = distinct.size() / 2;

        List<Integer> newList1 = new ArrayList<>(common);
        newList1.addAll(distinct.subList(0, halfSize));

        List<Integer> newList2 = new ArrayList<>(common);
        newList2.addAll(distinct.subList(halfSize, distinct.size()));

        return List.of(
            new Individual(newList1),
            new Individual(newList2)
        );
    }
}
