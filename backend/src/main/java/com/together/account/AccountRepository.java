package com.together.account;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class AccountRepository {
    private final JdbcClient jdbc;

    AccountRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    int insert(UUID id, String email, String hash, String name, LocalDate birthDate) {
        return jdbc.sql("""
                INSERT INTO accounts(id, email, password_hash, display_name, birth_date)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT (email) DO NOTHING
                """).params(id, email, hash, name, birthDate).update();
    }

    Optional<Credentials> credentials(String email) {
        return jdbc.sql("""
                SELECT id, password_hash FROM accounts
                WHERE email = ? AND suspended_at IS NULL
                """).param(email).query(Credentials.class).optional();
    }

    AccountApi.Profile profile(UUID id) {
        return jdbc.sql("""
                SELECT id, email, display_name AS name, bio, avatar_url, interests
                FROM accounts WHERE id = ?
                """).param(id).query(AccountApi.Profile.class).single();
    }

    void update(UUID id, AccountApi.ProfileUpdate profile, String avatarUrl) {
        jdbc.sql("""
                UPDATE accounts SET display_name = ?, bio = ?, avatar_url = ?, interests = ? WHERE id = ?
                """).param(profile.name().strip()).param(profile.bio().strip()).param(avatarUrl)
                .param(profile.interests().strip()).param(id).update();
    }

    record Credentials(UUID id, String passwordHash) {}
}
