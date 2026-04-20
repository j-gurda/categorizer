package com.gurda.categorizer.domain.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import com.gurda.categorizer.domain.entity.User;

class UserRepositoryTest extends RepositoryTestBase {

    @Autowired
    UserRepository repo;

    @Autowired
    EntityManager em;

    // ── findById ──────────────────────────────────────────────────────────────

    @Test
    void shouldReturnUserwhenExistingIdQueried() {
        // given
        var saved = repo.saveAndFlush(new User("Alice", "alice@repo-test.com"));
        em.clear();

        // when
        var found = repo.findById(saved.getId());

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Alice");
        assertThat(found.get().getEmail()).isEqualTo("alice@repo-test.com");
        assertThat(found.get().getCreatedAt()).isNotNull();
    }

    // ── findByEmail ───────────────────────────────────────────────────────────

    @Test
    void shouldReturnUserwhenRegisteredEmailQueried() {
        // given
        repo.saveAndFlush(new User("Bob", "bob@repo-test.com"));
        em.clear();

        // when
        var found = repo.findByEmail("bob@repo-test.com");

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Bob");
    }

    @Test
    void shouldReturnEmptywhenUnknownEmailQueried() {
        // given — no user with this email exists

        // when
        var found = repo.findByEmail("nobody@repo-test.com");

        // then
        assertThat(found).isEmpty();
    }

    // ── existsByEmail ─────────────────────────────────────────────────────────

    @Test
    void shouldReturnTruewhenEmailAlreadyRegistered() {
        // given
        repo.saveAndFlush(new User("Carol", "carol@repo-test.com"));

        // when / then
        assertThat(repo.existsByEmail("carol@repo-test.com")).isTrue();
    }

    @Test
    void shouldReturnFalsewhenEmailNotRegistered() {
        // given — no user with this email

        // when / then
        assertThat(repo.existsByEmail("ghost@repo-test.com")).isFalse();
    }

    // ── unique email constraint ───────────────────────────────────────────────

    @Test
    void shouldThrowDataIntegrityViolationwhenEmailAlreadyRegistered() {
        // given
        repo.saveAndFlush(new User("Dave", "dave@repo-test.com"));

        // when / then
        assertThatThrownBy(() -> repo.saveAndFlush(new User("Dave 2", "dave@repo-test.com")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
