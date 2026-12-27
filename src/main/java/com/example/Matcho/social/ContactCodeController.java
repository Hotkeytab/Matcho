package com.example.Matcho.social;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.UserRepository;
import java.security.Principal;
import java.util.Locale;
import jakarta.persistence.EntityManager;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@Transactional
@RequestMapping("/api/contact-code")
public class ContactCodeController implements ApplicationRunner {
    private final UserRepository users;
    private final CurrentUser current;
    private final Contacts contacts;
    private final EntityManager db;

    ContactCodeController(UserRepository users, CurrentUser current, Contacts contacts, EntityManager db) {
        this.users = users;
        this.current = current;
        this.contacts = contacts;
        this.db = db;
    }

    @Override public void run(ApplicationArguments args) {
        while (true) {
            var members = db.createQuery("from User u where u.matchoCode is null", User.class)
                .setMaxResults(200).getResultList();
            if (members.isEmpty()) return;
            members.forEach(User::assignMatchoCode);
            db.flush();
            db.clear();
        }
    }

    public record Code(String code) {}
    public record Result(String username, String relation) {}

    private User resolve(long owner, Code input) {
        String code = input.code() == null ? "" : input.code().trim().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-HJ-NP-Z2-9]{12}")) throw new ResponseStatusException(NOT_FOUND);
        User member = users.findByMatchoCode(code);
        if (member == null || member.getId() == owner || !"active".equalsIgnoreCase(member.getStatus())
                || contacts.excluded(owner, member.getId())) throw new ResponseStatusException(NOT_FOUND);
        return member;
    }

    @PostMapping
    public Result find(Principal principal, @RequestBody Code input) {
        long owner = current.id(principal);
        var member = resolve(owner, input);
        var graph = contacts.lists(owner);
        long id = member.getId();
        return new Result(member.getUsername(), graph.friends().contains(id) ? "FRIEND"
            : graph.incoming().contains(id) ? "INCOMING" : graph.outgoing().contains(id) ? "SENT" : "NONE");
    }

    @PostMapping("/invite")
    @ResponseStatus(NO_CONTENT)
    public void invite(Principal principal, @RequestBody Code input) {
        long owner = current.id(principal);
        contacts.invite(owner, resolve(owner, input).getId());
    }
}
