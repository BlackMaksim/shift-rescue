package com.shiftrescue.web;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@Profile("pilot")
@EnableWebSecurity
@EnableConfigurationProperties(PilotSecurity.Settings.class)
class PilotSecurity {
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");

    @Bean
    SecurityFilterChain pilotFilterChain(HttpSecurity http) {
        return http.authorizeHttpRequests(requests -> requests
                    .requestMatchers(HttpMethod.GET, "/shift-rescue.css", "/health").permitAll()
                    .anyRequest().authenticated())
                .formLogin(login -> login.loginPage("/login").defaultSuccessUrl("/events").failureUrl("/login?error=1").permitAll())
                .logout(logout -> logout.logoutSuccessUrl("/login?logout=1").permitAll())
                .build();
    }

    @Bean
    PasswordEncoder pilotPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    InMemoryUserDetailsManager pilotUsers(Settings settings, PasswordEncoder encoder) {
        if (settings.accounts() == null || settings.accounts().isEmpty()) {
            throw new IllegalStateException("Configure at least one ShiftRescue pilot account.");
        }
        Set<String> usernames = new HashSet<>();
        var users = new InMemoryUserDetailsManager();
        for (Account account : settings.accounts()) {
            if (account.username() == null || !USERNAME.matcher(account.username()).matches()
                    || !usernames.add(account.username())) {
                throw new IllegalStateException("Pilot usernames must be unique lowercase account IDs.");
            }
            String password = account.password();
            if (password == null || password.isBlank() || password.length() < 12
                    || password.getBytes(StandardCharsets.UTF_8).length > 72) {
                throw new IllegalStateException("Pilot passwords must contain at least 12 characters and at most 72 UTF-8 bytes.");
            }
            users.createUser(User.withUsername(account.username()).password(encoder.encode(password))
                    .roles("COORDINATOR").build());
        }
        return users;
    }

    @Bean
    PilotSearchLimit pilotSearchLimit() {
        return new PilotSearchLimit(java.time.Clock.systemUTC());
    }

    static String owner(Principal principal) {
        return principal == null ? "" : principal.getName();
    }

    @ConfigurationProperties("shiftrescue.pilot")
    record Settings(List<Account> accounts) {}

    record Account(String username, String password) {}
}
