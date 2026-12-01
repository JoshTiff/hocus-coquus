package com.hocuscoquus.hocuscoquus.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.repository.AccountRepository;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;

/**
 * Creates, updates, and deletes dietary restrictions owned by the authenticated account.
 */
@Service
public class AccountDietaryRestrictionService {
    private final AccountRepository accountRepository;
    private final IngredientRepository ingredientRepository;

    /**
     * Creates a restriction and links its manually selected saved ingredients.
     *
     * @param accountRepository account and restriction persistence
     * @param ingredientRepository lookup and persistence for linked ingredients
     */
    public AccountDietaryRestrictionService(
            AccountRepository accountRepository,
            IngredientRepository ingredientRepository) {
        this.accountRepository = accountRepository;
        this.ingredientRepository = ingredientRepository;
    }

    /**
     * Saves a new restriction for the authenticated account.
     *
     * @param restriction restriction name and saved ingredient IDs to associate
     * @return the persisted restriction with its manually selected ingredients
     * @throws IllegalArgumentException if the restriction or ingredient IDs are invalid,
     *         or the account already has a restriction with that name
     * @throws AccessDeniedException if no authenticated account is available
     * @throws IllegalStateException if the authenticated account cannot be found or
     *         the new restriction was not persisted
     */
    @Transactional
    public DietaryRestriction createDietaryRestriction(DietaryRestriction restriction) {
        return createDietaryRestriction(restriction, List.of());
    }

    @Transactional
    public DietaryRestriction createDietaryRestriction(
            DietaryRestriction restriction, List<String> ingredientNames) {
        if (restriction == null
                || restriction.getDietaryRestrictionId() != 0
                || restriction.getDietaryRestrictionName() == null
                || restriction.getDietaryRestrictionName().isBlank()
                || restriction.getDietaryRestrictionName().length() > 255) {
            throw new IllegalArgumentException("Invalid dietary restriction");
        }

        long accountId = getAuthenticatedAccountId();
        Account account = accountRepository.findById(accountId);
        if (account == null) {
            throw new IllegalStateException("Authenticated account no longer exists");
        }

        String name = restriction.getDietaryRestrictionName().trim();
        if (account.getDietaryRestrictions().stream()
                .anyMatch(existing -> name.equalsIgnoreCase(
                        existing.getDietaryRestrictionName()))) {
            throw new IllegalArgumentException("Dietary restriction already exists: " + name);
        }

        List<Ingredient> ingredients = resolveIngredients(
                restriction.getIngredients(), ingredientNames);
        restriction.setDietaryRestrictionName(name);
        restriction.setAccount(account);
        restriction.setIngredients(ingredients);
        account.getDietaryRestrictions().add(restriction);
        // The account cascade persists the restriction before ingredient links are saved.
        Account savedAccount = accountRepository.saveAndFlush(account);

        DietaryRestriction savedRestriction = savedAccount.getDietaryRestrictions().stream()
                .filter(saved -> name.equalsIgnoreCase(
                        saved.getDietaryRestrictionName()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Dietary restriction was not persisted"));
        savedRestriction.setIngredients(ingredients);

        // Ingredients own the join table, so add the restriction on that side.
        for (Ingredient ingredient : ingredients) {
            ingredient.getDietaryRestriction().add(savedRestriction);
        }
        ingredientRepository.saveAll(ingredients);
        return savedRestriction;
    }

    /**
     * Updates an account-owned restriction and replaces its associated ingredients.
     *
     * @param dietaryRestrictionId restriction ID
     * @param updates new name and existing ingredient IDs
     * @param ingredientNames names of additional ingredients to create or reuse
     * @return updated restriction, or {@code null} if it is not owned by the account
     */
    @Transactional
    public DietaryRestriction updateDietaryRestriction(
            long dietaryRestrictionId,
            DietaryRestriction updates,
            List<String> ingredientNames) {
        if (dietaryRestrictionId <= 0) {
            return null;
        }
        if (updates == null
                || updates.getDietaryRestrictionName() == null
                || updates.getDietaryRestrictionName().isBlank()
                || updates.getDietaryRestrictionName().length() > 255) {
            throw new IllegalArgumentException("Invalid dietary restriction");
        }

        long accountId = getAuthenticatedAccountId();
        Account account = accountRepository.findById(accountId);
        if (account == null) {
            return null;
        }

        DietaryRestriction existing = account.getDietaryRestrictions().stream()
                .filter(restriction -> restriction.getDietaryRestrictionId()
                        == dietaryRestrictionId)
                .findFirst()
                .orElse(null);
        if (existing == null) {
            return null;
        }

        String name = updates.getDietaryRestrictionName().trim();
        if (account.getDietaryRestrictions().stream()
                .anyMatch(restriction -> restriction.getDietaryRestrictionId()
                        != dietaryRestrictionId
                        && name.equalsIgnoreCase(restriction.getDietaryRestrictionName()))) {
            throw new IllegalArgumentException("Dietary restriction already exists: " + name);
        }

        List<Ingredient> oldIngredients = new ArrayList<>(existing.getIngredients());
        List<Ingredient> newIngredients = resolveIngredients(
                updates.getIngredients(), ingredientNames);
        for (Ingredient ingredient : oldIngredients) {
            ingredient.getDietaryRestriction().removeIf(
                    restriction -> restriction.getDietaryRestrictionId()
                            == dietaryRestrictionId);
        }

        existing.setDietaryRestrictionName(name);
        existing.setIngredients(newIngredients);
        for (Ingredient ingredient : newIngredients) {
            if (ingredient.getDietaryRestriction().stream()
                    .noneMatch(restriction -> restriction.getDietaryRestrictionId()
                            == dietaryRestrictionId)) {
                ingredient.getDietaryRestriction().add(existing);
            }
        }
        accountRepository.save(account);

        Map<Long, Ingredient> changedIngredients = new LinkedHashMap<>();
        for (Ingredient ingredient : oldIngredients) {
            changedIngredients.put(ingredient.getIngredientId(), ingredient);
        }
        for (Ingredient ingredient : newIngredients) {
            changedIngredients.put(ingredient.getIngredientId(), ingredient);
        }
        ingredientRepository.saveAll(changedIngredients.values());
        return existing;
    }

    /**
     * Removes one of the authenticated account's restrictions and its ingredient links.
     *
     * @param dietaryRestrictionId ID of the restriction to remove
     * @return {@code true} if it belonged to the account and was removed; otherwise
     *         {@code false}
     * @throws AccessDeniedException if no authenticated account is available
     */
    @Transactional
    public boolean deleteDietaryRestriction(long dietaryRestrictionId) {
        if (dietaryRestrictionId <= 0) {
            return false;
        }

        long accountId = getAuthenticatedAccountId();
        Account account = accountRepository.findById(accountId);
        if (account == null) {
            return false;
        }

        DietaryRestriction toDelete = account.getDietaryRestrictions().stream()
                .filter(restriction -> restriction.getDietaryRestrictionId()
                        == dietaryRestrictionId)
                .findFirst()
                .orElse(null);
        if (toDelete == null) {
            return false;
        }

        // Clear the owning-side links before orphan removal deletes the restriction.
        List<Ingredient> ingredients = toDelete.getIngredients();
        for (Ingredient ingredient : ingredients) {
            ingredient.getDietaryRestriction().removeIf(
                    linkedRestriction -> linkedRestriction.getDietaryRestrictionId()
                            == dietaryRestrictionId);
        }
        account.getDietaryRestrictions().remove(toDelete);
        accountRepository.save(account);
        ingredientRepository.saveAll(ingredients);
        return true;
    }

    /**
     * Loads the saved ingredients named by a restriction request.
     *
     * @param requestedIngredients ingredient references containing database IDs
     * @return the persisted ingredients matching the supplied IDs
     * @throws IllegalArgumentException if an ID is missing, repeated, or invalid
     */
    private List<Ingredient> resolveIngredients(
            List<Ingredient> requestedIngredients, List<String> ingredientNames) {
        List<Long> ingredientIds = requestedIngredients == null
                ? new ArrayList<>()
                : new ArrayList<>(requestedIngredients.size());
        Set<Long> uniqueIds = new HashSet<>();
        if (requestedIngredients != null) {
            for (Ingredient ingredient : requestedIngredients) {
                if (ingredient == null
                        || ingredient.getIngredientId() <= 0
                        || !uniqueIds.add(ingredient.getIngredientId())) {
                    throw new IllegalArgumentException(
                            "Dietary restriction ingredients must be unique saved ingredients");
                }
                ingredientIds.add(ingredient.getIngredientId());
            }
        }

        List<Ingredient> ingredients = ingredientRepository.findAllById(ingredientIds);
        if (ingredients.size() != ingredientIds.size()) {
            throw new IllegalArgumentException("One or more dietary restriction ingredients do not exist");
        }
        Map<Long, Ingredient> resolvedIngredients = new LinkedHashMap<>();
        for (Ingredient ingredient : ingredients) {
            resolvedIngredients.put(ingredient.getIngredientId(), ingredient);
        }

        if (ingredientNames != null) {
            Set<String> uniqueNames = new HashSet<>();
            for (String ingredientName : ingredientNames) {
                if (ingredientName == null
                        || ingredientName.isBlank()
                        || ingredientName.trim().length() > 255) {
                    throw new IllegalArgumentException("Invalid ingredient name");
                }
                String normalizedName = ingredientName.trim().toLowerCase(Locale.ROOT);
                if (!uniqueNames.add(normalizedName)) {
                    continue;
                }
                Ingredient ingredient = ingredientRepository.findByIngredientName(normalizedName);
                if (ingredient == null) {
                    ingredient = new Ingredient();
                    ingredient.setIngredientName(normalizedName);
                    ingredient = ingredientRepository.save(ingredient);
                }
                resolvedIngredients.putIfAbsent(ingredient.getIngredientId(), ingredient);
            }
        }
        return new ArrayList<>(resolvedIngredients.values());
    }

    /**
     * Gets the current account ID from Spring Security's authenticated principal.
     *
     * @return ID of the authenticated account
     * @throws AccessDeniedException if the principal is not an account user
     */
    private long getAuthenticatedAccountId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AccountDetails accountDetails)) {
            throw new AccessDeniedException("An authenticated account is required");
        }
        return accountDetails.getAccountId();
    }
}
