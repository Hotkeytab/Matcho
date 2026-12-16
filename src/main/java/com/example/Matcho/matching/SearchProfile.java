package com.example.Matcho.matching;

import com.example.Matcho.social.Preferences;
import java.util.Set;

/** Instantané privé de la recherche. Aucun âge ni critère ne transite dans MATCHED. */
record SearchProfile(String country, String gender, Integer age, Preferences.Settings filter, Set<Long> excluded) {
    boolean accepts(long id, SearchProfile other) {
        return !excluded.contains(id)
                && (filter.country() == null || filter.country().equalsIgnoreCase(other.country))
                && (filter.gender() == null || filter.gender().equalsIgnoreCase(other.gender))
                && (filter.minAge() == null || other.age != null && other.age >= filter.minAge())
                && (filter.maxAge() == null || other.age != null && other.age <= filter.maxAge());
    }
}
