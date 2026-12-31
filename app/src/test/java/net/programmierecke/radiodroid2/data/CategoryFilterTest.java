package net.programmierecke.radiodroid2.data;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CategoryFilterTest {

    private static DataCategory cat(String name, String label, int count) {
        DataCategory c = new DataCategory();
        c.Name = name;
        c.Label = label;
        c.UsedCount = count;
        return c;
    }

    @Test
    void filtersByPrefixFirstThenSubstringAcrossNameAndLabel() {
        List<DataCategory> all = Arrays.asList(
                cat("classic rock", null, 500),
                cat("rock", null, 900),
                cat("rockabilly", null, 120),
                cat("jazz", null, 400)
        );
        List<DataCategory> hits = CategoryFilter.filter(all, "rock");
        assertEquals(3, hits.size());
        assertEquals("rock", hits.get(0).Name);
        assertEquals("rockabilly", hits.get(1).Name);
        assertEquals("classic rock", hits.get(2).Name);

        List<DataCategory> countries = Arrays.asList(
                cat("US", "United States", 1000),
                cat("DE", "Germany", 800)
        );
        List<DataCategory> usHits = CategoryFilter.filter(countries, "united");
        assertEquals(1, usHits.size());
        assertEquals("US", usHits.get(0).Name);
    }
}
