package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * What every {@link OwnerAccounts} must do. It runs against the real database store and against the
 * in-memory fake, so the fake cannot drift from the database.
 */
abstract class OwnerAccountsContract {

    abstract OwnerAccounts accounts();

    @Test
    void createReturnsTheAccountWithAnIdAndADate() {
        OwnerAccount account = accounts().create("asha@example.com", "hash-1");

        assertThat(account.id()).isPositive();
        assertThat(account.email()).isEqualTo("asha@example.com");
        assertThat(account.passwordHash()).isEqualTo("hash-1");
        assertThat(account.createdAt()).isNotNull();
    }

    @Test
    void anAccountCanBeFoundByEmailAndById() {
        OwnerAccount created = accounts().create("find@example.com", "hash-1");

        assertThat(accounts().findByEmail("find@example.com")).get().isEqualTo(created);
        assertThat(accounts().findById(created.id())).get().isEqualTo(created);
    }

    @Test
    void unknownAccountsAreEmpty() {
        assertThat(accounts().findByEmail("nobody@example.com")).isEmpty();
        assertThat(accounts().findById(987_654_321)).isEmpty();
    }

    @Test
    void theSameEmailTwiceIsRejected() {
        accounts().create("dup@example.com", "hash-1");

        assertThatThrownBy(() -> accounts().create("dup@example.com", "hash-2"))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        assertThat(accounts().findByEmail("dup@example.com")).get().extracting(OwnerAccount::passwordHash)
                .isEqualTo("hash-1");
    }

    @Test
    void twoDifferentEmailsGetTwoDifferentIds() {
        OwnerAccount first = accounts().create("one@example.com", "h");
        OwnerAccount second = accounts().create("two@example.com", "h");

        assertThat(first.id()).isNotEqualTo(second.id());
    }

    @Test
    void anEmailThatIsNotLowercaseIsNotStored() {
        assertThatThrownBy(() -> accounts().create("Upper@Example.com", "hash-1"))
                .isInstanceOf(RuntimeException.class)
                .isNotInstanceOf(EmailAlreadyRegisteredException.class);
        assertThat(accounts().findByEmail("upper@example.com")).isEmpty();
    }

    @Test
    void theTextFormOfAnAccountNeverShowsTheHash() {
        OwnerAccount account = accounts().create("text@example.com", "SECRET-HASH-VALUE");

        assertThat(account.toString()).doesNotContain("SECRET-HASH-VALUE");
    }
}
