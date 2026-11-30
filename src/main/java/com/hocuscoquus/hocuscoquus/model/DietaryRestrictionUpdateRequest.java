package com.hocuscoquus.hocuscoquus.model;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Request body for renaming a dietary restriction and replacing its excluded ingredients.
 *
 * @param dietaryRestrictionName new restriction name
 * @param ingredientIds existing ingredient IDs that should remain linked
 * @param ingredientNames additional ingredient names to create or reuse
 */
public record DietaryRestrictionUpdateRequest(
        @NotBlank @Size(max = 255) String dietaryRestrictionName,
        List<@NotNull @Positive Long> ingredientIds,
        List<@NotBlank @Size(max = 255) String> ingredientNames) {
}
