package com.hocuscoquus.hocuscoquus.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.model.AccountProfileUpdateRequest;
import com.hocuscoquus.hocuscoquus.model.AccountUpdateRequest;
import com.hocuscoquus.hocuscoquus.repository.AccountRepository;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;

@Service
public class AccountService implements UserDetailsService {
    private final PasswordEncoder passwordEncoder;
    
    private final AccountRepository accountRepository;
    private final IngredientRepository ingredientRepository;

    /**
     * Creates the account service and its persistence dependencies.
     *
     * @param accountRepository account and account-owned restriction persistence
     * @param passwordEncoder encoder used for account passwords
     * @param ingredientRepository ingredient lookup and pantry persistence
     */
    public AccountService(
        AccountRepository accountRepository,
        PasswordEncoder passwordEncoder,
        IngredientRepository ingredientRepository) {

        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.ingredientRepository = ingredientRepository;
    }

    public Account createAccount(String firstName, String email, String password) {
        if (firstName == null || firstName.isBlank()
                || email == null || email.isBlank()
                || password == null || password.isBlank()) {
            throw new IllegalArgumentException("First name, email, and password are required.");
        }

        String normalizedEmail = email.trim();
        if (accountRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }

        Account account = new Account();
        account.setFirstName(firstName.trim());
        account.setEmail(normalizedEmail);
        account.setPassword(passwordEncoder.encode(password));
        return accountRepository.save(account);
    }

    public void deleteAccount(long accountId, String email, String password) {
        // Confirm account exists
        Account acc = accountRepository.findById(accountId);
        if (acc == null) {
            throw new IllegalArgumentException("Account not found for ID: " + accountId);
        }

        // Confirm requesting account is the same as account to delete
        if (!email.equals(acc.getEmail())) {
            throw new IllegalArgumentException(
                    "Account " + email + " attempting to delete account with email: " + acc.getEmail());
        }

        // Confirm password match
        String stored_password = accountRepository.findById(accountId).getPassword();
        if (!this.passwordEncoder.matches(password, stored_password)) {
            throw new IllegalArgumentException("Invalid password for ID: " + accountId);
        }

        // Archive the account
        acc.setArchived(true);
        accountRepository.save(acc);
    }

    @Transactional
    public Account updateAccountProfile(long accountId, AccountProfileUpdateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Account information is required.");
        }

        Account account = accountRepository.findById(accountId);
        if (account == null) {
            throw new IllegalArgumentException("Account not found.");
        }

        if (request.firstName() == null || request.email() == null) {
            throw new IllegalArgumentException("Name and email are required.");
        }

        String firstName = request.firstName().trim();
        String email = request.email().trim();
        if (firstName.isEmpty() || email.isEmpty()) {
            throw new IllegalArgumentException("Name and email are required.");
        }
        if (firstName.length() > 255 || email.length() > 255) {
            throw new IllegalArgumentException("Name and email must be 255 characters or fewer.");
        }
        if (!email.equalsIgnoreCase(account.getEmail())
                && accountRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }

        String newPassword = request.newPassword();
        boolean changePassword = newPassword != null && !newPassword.isEmpty();
        if (changePassword && (newPassword.isBlank()
                || request.currentPassword() == null
                || !passwordEncoder.matches(request.currentPassword(), account.getPassword()))) {
            throw new IllegalArgumentException(
                    "Enter your current password to change your password.");
        }

        account.setFirstName(firstName);
        account.setEmail(email);
        if (changePassword) {
            account.setPassword(passwordEncoder.encode(newPassword));
        }
        return accountRepository.save(account);
    }

    /**
     * Validates and applies account profile changes, including restriction names.
     *
     * @param accountId ID of the account to update
     * @param request requested password, pantry, or restriction changes
     * @return {@code true} when all requested changes are valid and saved;
     *         {@code false} when the request or account is invalid
     */
    @Transactional
    public boolean updateAccount(long accountId, AccountUpdateRequest request) {
        // Validate request and account
        if (request == null) {
            return false;
        }

        Account account = accountRepository.findById(accountId);
        if (account == null) {
            return false;
        }

        // Validate password change
        String newPassword = request.newPassword();
        boolean changePassword = newPassword != null && !newPassword.isEmpty();

        if (changePassword && (newPassword.isBlank()
                || request.currentPassword() == null
                || !passwordEncoder.matches(request.currentPassword(), account.getPassword()))) {
            return false;
        }

        // Validate ingredients
        List<Ingredient> ingredients = null;

        if (request.ingredientIds() != null) {
            Set<Long> ids = new HashSet<>();

            for (Long id : request.ingredientIds()) {
                if (id == null || id <= 0 || !ids.add(id)) {
                    return false;
                }
            }

            ingredients = ingredientRepository.findAllById(ids);

            if (ingredients.size() != ids.size()) {
                return false;
            }
        }

        // Validate dietary restrictions
        List<String> restrictions = null;

        if (request.dietaryRestrictionNames() != null) {
            restrictions = new ArrayList<>();
            Set<String> seen = new HashSet<>();

            for (String restriction : request.dietaryRestrictionNames()) {
                if (restriction == null || restriction.isBlank()) {
                    return false;
                }

                String name = restriction.trim().toLowerCase(Locale.ROOT);

                if (name.length() > 255 || !seen.add(name)) {
                    return false;
                }

                restrictions.add(name);
            }
        }

        // Apply changes after validation
        if (changePassword) {
            account.setPassword(passwordEncoder.encode(newPassword));
        }

        if (ingredients != null) {
            updateIngredients(account, ingredients);
        }

        if (restrictions != null) {
            updateDietaryRestrictions(account, restrictions);
        }

        accountRepository.save(account);
        return true;
    }

    private void updateIngredients(Account account, List<Ingredient> ingredients) {
        long accountId = account.getAccountId();

        Set<Long> requestedIds = new HashSet<>();
        for (Ingredient ingredient : ingredients) {
            requestedIds.add(ingredient.getIngredientId());
        }

        // Remove unselected associations
        for (Ingredient ingredient : ingredientRepository.findByAccounts_AccountId(accountId)) {
            if (!requestedIds.contains(ingredient.getIngredientId())) {
                ingredient.getAccounts().removeIf(
                        a -> a.getAccountId() == accountId);
            }
        }

        // Add selected associations
        for (Ingredient ingredient : ingredients) {
            boolean exists = ingredient.getAccounts().stream()
                    .anyMatch(a -> a.getAccountId() == accountId);

            if (!exists) {
                ingredient.getAccounts().add(account);
            }
        }

        // Keep inverse relationship synchronized
        account.getIngredients().clear();
        account.getIngredients().addAll(ingredients);
    }

    /**
     * Reconciles an account's saved restriction names with the supplied list.
     *
     * @param account account whose restrictions are being updated
     * @param names normalized restriction names to retain or create
     */
    private void updateDietaryRestrictions(Account account, List<String> names) {
        // Account cascade persists new restrictions and orphan removal deletes removed ones.
        List<DietaryRestriction> current =
                new ArrayList<>(account.getDietaryRestrictions());

        Set<String> requestedNames = new HashSet<>();
        for (String name : names) {
            requestedNames.add(name.toLowerCase(Locale.ROOT));
        }

        // Remove unselected restrictions
        for (DietaryRestriction restriction : current) {
            String name = restriction.getDietaryRestrictionName()
                    .trim().toLowerCase(Locale.ROOT);

            if (!requestedNames.contains(name)) {
                // Remove owning-side ingredient associations
                for (Ingredient ingredient : restriction.getIngredients()) {
                    ingredient.getDietaryRestriction().removeIf(
                            r -> r.getDietaryRestrictionId()
                                    == restriction.getDietaryRestrictionId());
                }

                account.getDietaryRestrictions().removeIf(
                        r -> r.getDietaryRestrictionId()
                                == restriction.getDietaryRestrictionId());

            }
        }

        // Create newly selected restrictions
        for (String name : names) {
            boolean exists = current.stream()
                    .anyMatch(r -> r.getDietaryRestrictionName()
                            .trim().equalsIgnoreCase(name));

            if (!exists) {
                DietaryRestriction restriction = new DietaryRestriction();
                restriction.setDietaryRestrictionName(name);
                restriction.setAccount(account);

                account.getDietaryRestrictions().add(restriction);
            }
        }
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        Account account = accountRepository.findByEmail(email);
        if (account == null) {
            throw new UsernameNotFoundException("Account not found for email: " + email);
        }

        return new AccountDetails(account);
    }

    public Account getAccountByID(long accountID) {
        Account account = accountRepository.findById(accountID);
        if (account == null) {
            throw new UsernameNotFoundException("Account not found for account ID: " + accountID);
        }
        return account;
    }

    /**
     * Retrieves restrictions owned by an account through the account repository.
     *
     * @param accountId ID of the account to query
     * @return the account's saved dietary restrictions
     */
    public List<DietaryRestriction> getDietaryRestrictionsForAccount(long accountId) {
        return accountRepository.findDietaryRestrictionsByAccountId(accountId);
    }

    /**
     * Retrieves the ingredients saved in an account's pantry.
     *
     * @param accountId ID of the account to query
     * @return ingredients associated with the account
     */
    public List<Ingredient> getPantryIngredientsForAccount(long accountId) {
        return ingredientRepository.findByAccounts_AccountId(accountId);
    }
}
