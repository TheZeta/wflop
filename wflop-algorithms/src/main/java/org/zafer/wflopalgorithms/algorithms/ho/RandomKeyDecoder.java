package org.zafer.wflopalgorithms.algorithms.ho;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Deterministic top-K decoding within a run, including ties. */
final class RandomKeyDecoder {
    private final int cells;
    private final int turbines;
    private final int[] tiePriority;

    RandomKeyDecoder(int cells, int turbines, Random random) {
        if (cells < 1 || turbines < 1 || turbines > cells)
            throw new IllegalArgumentException("Invalid grid or turbine count");
        this.cells = cells;
        this.turbines = turbines;
        tiePriority = new int[cells];
        for (int i = 0; i < cells; i++) tiePriority[i] = i;
        // Fixed seeded random tie priority avoids systematically favoring low grid indices.
        for (int i = cells - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int temp = tiePriority[i]; tiePriority[i] = tiePriority[j]; tiePriority[j] = temp;
        }
    }

    List<Integer> decode(double[] keys) {
        if (keys.length != cells) throw new IllegalArgumentException("Unexpected key count");
        Integer[] indices = new Integer[cells];
        for (int i = 0; i < cells; i++) {
            if (!Double.isFinite(keys[i])) throw new IllegalArgumentException("Non-finite key");
            indices[i] = i;
        }
        Arrays.sort(indices, (a, b) -> {
            int comparison = Double.compare(keys[b], keys[a]);
            return comparison != 0 ? comparison : Integer.compare(tiePriority[a], tiePriority[b]);
        });
        List<Integer> selected = new ArrayList<>(turbines);
        for (int i = 0; i < turbines; i++) selected.add(indices[i]);
        // Canonical order avoids floating-point summation differences for identical layouts.
        selected.sort(Integer::compareTo);
        return selected;
    }
}
