package com.example.Matcho.matching;

import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.social.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;

/** Prépare les critères une fois par recherche et enregistre chaque paire dans une transaction. */
@Service
class MatchDirectory {
    private final PreferenceStore preferences;
    private final Blocks blocks;
    private final UserRepository users;
    private final Encounters encounters;
    private final Presence presence;
    private final Contacts contacts;

    MatchDirectory(PreferenceStore preferences, Blocks blocks, UserRepository users, Encounters encounters, Presence presence,
                   Contacts contacts) {
        this.preferences=preferences;
        this.blocks=blocks;
        this.users=users;
        this.encounters=encounters;
        this.presence=presence;
        this.contacts=contacts;
    }

    SearchProfile lookup(long id, Set<Long> incidents) {
        presence.touch(id);
        var denied=new HashSet<>(incidents);
        denied.addAll(blocks.excluded(id));
        // Déjà amis (match ou invitation acceptée) : on se retrouve par appel direct, plus au hasard.
        denied.addAll(contacts.lists(id).friends());
        var member=users.findById(id).orElse(null);
        Integer age=member==null || member.getDateOfBirth()==null ? null :
                Period.between(member.getDateOfBirth(),LocalDate.now(ZoneOffset.UTC)).getYears();
        return new SearchProfile(member==null ? null : member.getCountry(), member==null ? null : member.getGender(),
                age, preferences.settings(id), denied);
    }

    void record(long first,long second,UUID room,Instant now,boolean direct) {
        encounters.saveAll(List.of(new Encounter(first,second,room,now,direct),new Encounter(second,first,room,now,direct)));
    }
}
