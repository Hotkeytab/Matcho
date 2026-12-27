package com.example.Matcho;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;

import com.example.Matcho.User.model.Role;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.RoleRepository;
import com.example.Matcho.User.repository.UserRepository;

/** Sans SMTP, matcho.mail.dev-log=true affiche le code dans la console pour confirmer l’adresse en local. */
@SpringBootTest(properties = "matcho.mail.dev-log=true")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class DevMailTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;

    private User account() {
        Role role = roles.findByName("USER");
        if (role == null) {
            role = new Role();
            role.setName("USER");
            role.setUpdatedAt(LocalDateTime.now());
            role = roles.save(role);
        }
        var user = new User();
        String name = UUID.randomUUID().toString();
        user.setUsername(name);
        user.setEmail(name + "@example.org");
        user.setPassword("hash");
        user.setRole(role);
        user.setStatus("active");
        user.setFirstName("Dev");
        user.setLastName("Mail");
        user.setGender("other");
        user.setUpdatedAt(LocalDateTime.now());
        return users.save(user);
    }

    @Test void codeIsPrintedAndConfirmsEmail(CapturedOutput output) throws Exception {
        var member = account();
        mvc.perform(post("/api/auth/email/send").with(user(member.getUsername()))).andExpect(status().isAccepted());
        var match = Pattern.compile("\\[DEV] Code VERIFY pour le compte " + member.getId() + " \\(.*\\) : ([0-9a-f-]{36})")
                .matcher(output.getOut());
        assertTrue(match.find(), "le code doit apparaître dans la console");
        mvc.perform(post("/api/auth/email/confirm").with(user(member.getUsername())).contentType("application/json")
                .content("{\"code\":\"" + match.group(1) + "\"}")).andExpect(status().isNoContent());
        assertTrue(users.findById(member.getId()).orElseThrow().isEmailVerified());
        // Usage unique : le même code est refusé une seconde fois.
        mvc.perform(post("/api/auth/email/confirm").with(user(member.getUsername())).contentType("application/json")
                .content("{\"code\":\"" + match.group(1) + "\"}")).andExpect(status().isUnauthorized());
    }
}
