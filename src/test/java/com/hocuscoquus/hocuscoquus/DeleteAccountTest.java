package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.repository.AccountRepository;
import com.hocuscoquus.hocuscoquus.service.AccountService;

@SpringBootTest
@Transactional
public class DeleteAccountTest {
    @Autowired
    AccountService accountService;

    @Autowired
    AccountRepository accountRepository;

    private static final String PASSWORD = "password";

    private String uniqueEmail() {
        return "test" + UUID.randomUUID() + "@test.com";
    }

    @Test
    public void testingAccountNotFound() {
        // Confirm account with an invalid id doesn't exist
        long missingId = -999;
        assertNull(accountRepository.findById(missingId));

        // Delete non-existent account
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accountService.deleteAccount(missingId, uniqueEmail(), PASSWORD));
        assertTrue(ex.getMessage().contains("Account not found"));
    }

    @Test
    public void testingEmailMismatch() {
        // Create account for realEmail
        String realEmail = uniqueEmail();
        Account created = accountService.createAccount("Test", realEmail, PASSWORD);
        long id = created.getAccountId();

        // Create an email that's guaranteed to be different from realEmail
        String wrongEmail = realEmail + "xyz";

        // Correct password, but email doesn't match the account
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accountService.deleteAccount(id, wrongEmail, PASSWORD));
        assertTrue(ex.getMessage().contains("attempting to delete account"));

        // Account for realEmail should still exist
        Account after = accountRepository.findById(id);
        assertNotNull(after);
        assertFalse(after.isArchived());
        assertTrue(new AccountDetails(after).isEnabled());
    }

    @Test
    public void testingPasswordMismatch() {
        // Create account
        String email = uniqueEmail();
        Account created = accountService.createAccount("Test", email, PASSWORD);
        long id = created.getAccountId();

        // Create a password that's guaranteed to be different from the account's
        String wrongPassword = PASSWORD + "xyz";

        // Correct email, but wrong password
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> accountService.deleteAccount(id, email, wrongPassword));
        assertTrue(ex.getMessage().contains("Invalid password"));

        // Account should still exist
        Account after = accountRepository.findById(id);
        assertNotNull(after);
        assertFalse(after.isArchived());
    }

    @Test
    public void testingValidCredentials() {
        // Create account
        String email = uniqueEmail();
        Account created = accountService.createAccount("Test", email, PASSWORD);
        long id = created.getAccountId();

        // Confirm that account exists
        assertFalse(accountRepository.findById(id).isArchived());

        // Delete the account
        accountService.deleteAccount(id, email, PASSWORD);

        // Account still exists, but is archived
        Account after = accountRepository.findById(id);
        assertNotNull(after);
        assertTrue(after.isArchived());

        // Confirm account can still be retrieved by email
        assertNotNull(accountRepository.findByEmail(email));

        // Confirm account can no longer log in
        assertFalse(new AccountDetails(after).isEnabled());
    }
}
