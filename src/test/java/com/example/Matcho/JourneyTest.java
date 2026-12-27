package com.example.Matcho;

import com.example.Matcho.astral.Journey;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class JourneyTest {
    @Test void simulateProfilesAndThresholds() {
        for (int n=1;n<=100;n++) assertEquals(n,Journey.level((n-1)*(n+2)));
        for (int i=0;i<5000;i++) {
            Journey j = new Journey();
            j.visit(20460);
            j.apply("hatch","",0);
            for (int k=0;k<=i%8;k++) {
                j.visit(20460);
                j.apply("care","",0);
                if (i%2==0) {
                    j.apply("explore","JP",0);
                    j.apply("explore","TN",0);
                    j.apply("quiz","JP",0);
                    j.apply("puzzle","BR",0);
                    j.apply("exchange","",0);
                }
            }
            assertEquals(i%2==0 ? 15 : 2,j.today);
            assertEquals(i%2==0 ? 30 : 7,j.crystals);
        }
    }

    @Test void travelAndResumption() {
        Journey j = new Journey();
        j.visit(20460);
        j.apply("depart","TN",1000);
        assertThrows(RuntimeException.class,()->j.apply("claim","",1001));
        j.visit(20465);
        j.apply("claim","",1000000000);
        assertTrue(j.souvenirs.contains("TN"));
        assertEquals(2,j.visits);
        assertThrows(RuntimeException.class,()->j.apply("claim","",1000000000));
        j.crystals = 50;
        j.apply("buy","shades",0);
        assertThrows(RuntimeException.class,()->j.apply("buy","shades",0));
        assertEquals(0,j.crystals);
    }

    @Test void birthdayAndGrade() {
        var date=LocalDate.of(2026,1,31);
        assertEquals(1,Journey.grade(date,date.plusMonths(1)));
        assertEquals(7,Journey.grade(date,date.plusYears(5)));
        assertEquals(0,Journey.zodiac(LocalDate.of(1999,3,21)));
        assertEquals(11,Journey.zodiac(LocalDate.of(1999,3,20)));
    }
}
