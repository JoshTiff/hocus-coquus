package com.hocuscoquus.hocuscoquus;

import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.repository.AccountRepository;
import com.hocuscoquus.hocuscoquus.service.AccountService;

@SpringBootTest
@Transactional
public class CreateAccountTest {
    @Autowired
    AccountService accountService;

    @Autowired
    AccountRepository accountRepository;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void createAccount() {
        // Call createAccount from the account service
        String email = "test" + UUID.randomUUID() + "@test.com";
        String password = "password";
        Account created = accountService.createAccount("Test", email, password);

        // Check that the values inside the new Account object are the same (password too using passwordEncoder)
        assertNotNull(created);
        assertTrue(created.getAccountId() > 0);
        assertEquals("Test", created.getFirstName());
        assertEquals(email, created.getEmail());
        assertTrue(passwordEncoder.matches(password, created.getPassword()));

        // Ensure the account is persisted in the database
        Account persisted = accountRepository.findById(created.getAccountId());
        assertNotNull(persisted);
        assertEquals(created.getAccountId(), persisted.getAccountId());
        assertEquals("Test", persisted.getFirstName());
        assertEquals(email, persisted.getEmail());
        assertTrue(passwordEncoder.matches(password, persisted.getPassword()));
        assertFalse(persisted.isArchived());
    }

    static Stream<Arguments> missingRequiredFields() {
        return Stream.of(
                Arguments.of(null, "test@example.com", "password"),
                Arguments.of("", "test@example.com", "password"),
                Arguments.of("   ", "test@example.com", "password"),
                Arguments.of("Test", null, "password"),
                Arguments.of("Test", "", "password"),
                Arguments.of("Test", "   ", "password"),
                Arguments.of("Test", "test@example.com", null),
                Arguments.of("Test", "test@example.com", ""),
                Arguments.of("Test", "test@example.com", "   "));
    }

    @ParameterizedTest
    @MethodSource("missingRequiredFields")
    void createAccount_missingOrBlankRequiredField_throws(
            String firstName,
            String email,
            String password) {

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> accountService.createAccount(firstName, email, password));

        assertEquals("First name, email, and password are required.",
                exception.getMessage());
    }

    @Test
    void createAccount_duplicateEmail_throws() {
        String email = "duplicate" + UUID.randomUUID() + "@test.com";
        Account first = accountService.createAccount(
                "First",
                email,
                "firstPassword");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> accountService.createAccount(
                        "Second",
                        "  " + email + "  ",
                        "secondPassword"));

        assertEquals("An account with this email already exists.",
                exception.getMessage());
        Account persisted = accountRepository.findByEmail(email);
        assertNotNull(persisted);
        assertEquals(first.getAccountId(), persisted.getAccountId());
        assertEquals("First", persisted.getFirstName());
    }

    @Test
    void createAccount_trimsNameAndEmailBeforePersistence() {
        String email = "trimmed" + UUID.randomUUID() + "@test.com";

        Account created = accountService.createAccount(
                "  Test Name  ",
                "  " + email + "  ",
                "password");

        assertEquals("Test Name", created.getFirstName());
        assertEquals(email, created.getEmail());
        assertNotNull(accountRepository.findByEmail(email));
    }

    @Test
    void createAccount_passwordIsEncodedWithoutTrimming() {
        String email = "password" + UUID.randomUUID() + "@test.com";
        String password = "  password with spaces  ";

        Account created = accountService.createAccount(
                "Test",
                email,
                password);

        assertTrue(passwordEncoder.matches(password, created.getPassword()));
        assertFalse(passwordEncoder.matches(password.trim(), created.getPassword()));
    }
}
