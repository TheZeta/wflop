package org.zafer.wflopmodel.wind;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class WindProfileTest {

    @ParameterizedTest
    @CsvSource({
        "0, 0",
        "90, 270",
        "270, 90",
        "170, 190",
        "190, 170",
        "180, 180"
    })
    void transformsAngle_whenWindProfileInstantiated(int input, int expected) {
        // Given && When
        WindProfile windProfile = new WindProfile(12.0, input, 0.5);

        // Then
        assertEquals(expected, windProfile.getAngle());
    }
}
