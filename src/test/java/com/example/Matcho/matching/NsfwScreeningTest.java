package com.example.Matcho.matching;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static com.example.Matcho.matching.PhotoScreening.Verdict.*;

class NsfwScreeningTest {
    @Test void combinesSensitiveClassesAndRejectsBrokenScores() {
        assertEquals(SENSITIVE, NsfwScreening.classify(new float[]{0,.25f,.2f,.25f,.3f},.7f));
        assertEquals(CLEAR, NsfwScreening.classify(new float[]{0,0,1,0,0},.7f));
        assertEquals(UNAVAILABLE, NsfwScreening.classify(new float[]{0,0,Float.NaN,0,0},.7f));
        assertEquals(UNAVAILABLE, NsfwScreening.classify(new float[5],.7f));
    }
}
