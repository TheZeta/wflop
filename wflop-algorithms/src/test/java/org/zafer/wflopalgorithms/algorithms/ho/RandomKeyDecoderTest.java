package org.zafer.wflopalgorithms.algorithms.ho;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Random;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;

class RandomKeyDecoderTest {
    @Test void selectsLargestKeysIncludingUnboundedMaleKeys() {
        var decoder = new RandomKeyDecoder(5, 2, new Random(42));
        assertEquals(List.of(1, 3), decoder.decode(new double[]{-1, 2, .3, 1.5, .4}));
    }
    @Test void tiesAreStableAndUnique() {
        var decoder = new RandomKeyDecoder(100, 39, new Random(42));
        var first = decoder.decode(new double[100]);
        assertEquals(39, first.size());
        assertEquals(39, new HashSet<>(first).size());
        assertEquals(first, decoder.decode(new double[100]));
        assertEquals(first, new RandomKeyDecoder(100, 39, new Random(42)).decode(new double[100]));
    }
    @Test void supportsFullGrid() {
        assertEquals(List.of(0,1,2), new RandomKeyDecoder(3,3,new Random(42)).decode(new double[3]));
    }
}
