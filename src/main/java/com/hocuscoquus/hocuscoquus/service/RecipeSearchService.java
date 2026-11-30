package com.hocuscoquus.hocuscoquus.service;

import java.util.List;
import java.util.HashSet;
import java.util.Set;

import com.hocuscoquus.hocuscoquus.model.ReactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.repository.RecipeRepository;

@Service
public class RecipeSearchService {

	private final RecipeRepository recipeRepository;
	
	public RecipeSearchService(RecipeRepository recipeRepository) {
		this.recipeRepository = recipeRepository;
	}

	public List<Recipe> searchRecipesByName(String name) {
		return recipeRepository.findByRecipeName(name);
	}
	
	
	/**
	 * This method returns a list of recipes which match the supplied ingredients in descending order of how many of the ingredients were in the recipe
	 * @param ingredients
	 * @return list of recipes matching specified ingredients
	 */
	public List<Recipe> searchRecipesByIngredients(List<Ingredient> ingredients) {
		return recipeRepository.findByIngredients(ingredients);
	}

	/**
	 * Executes the paged recipe query after restriction IDs have been validated and
	 * resolved by the public search method.
	 *
	 * @param dietaryRestrictions account-owned restrictions to apply
	 * @param pageable requested page and sort
	 * @return recipes that comply with all supplied restrictions
	 */
	private Page<Recipe> searchRecipesByDietaryRestrictions(
			List<DietaryRestriction> dietaryRestrictions, Pageable pageable) {
		return recipeRepository.findPageRecipesWithoutDietaryRestrictions(
				dietaryRestrictions, ReactionType.POSITIVE, pageable);
	}

	/**
	 * Searches with selected restrictions, after confirming every selection belongs
	 * to the account-provided restriction list.
	 *
	 * @param accountRestrictions restrictions owned by the authenticated account
	 * @param selectedIds selected IDs, or empty/null to apply all saved restrictions
	 * @param pageable requested page and sort
	 * @return matching recipes
	 * @throws IllegalArgumentException when a selected ID is invalid or not owned
	 */
	public Page<Recipe> searchRecipesByDietaryRestrictions(
			List<DietaryRestriction> accountRestrictions,
			List<Long> selectedIds,
			Pageable pageable) {
		List<DietaryRestriction> selectedRestrictions =
				selectDietaryRestrictions(accountRestrictions, selectedIds);
		return searchRecipesByDietaryRestrictions(selectedRestrictions, pageable);
	}

	private List<DietaryRestriction> selectDietaryRestrictions(
			List<DietaryRestriction> accountRestrictions, List<Long> selectedIds) {
		if (selectedIds == null || selectedIds.isEmpty()) {
			return accountRestrictions;
		}

		Set<Long> requestedIds = new HashSet<>();
		for (Long id : selectedIds) {
			if (id == null || id <= 0) {
				throw new IllegalArgumentException(
						"Choose dietary restrictions saved to your account.");
			}
			requestedIds.add(id);
		}

		List<DietaryRestriction> selectedRestrictions = accountRestrictions.stream()
				.filter(restriction -> requestedIds.contains(
						restriction.getDietaryRestrictionId()))
				.toList();
		if (selectedRestrictions.size() != requestedIds.size()) {
			throw new IllegalArgumentException(
					"Choose dietary restrictions saved to your account.");
		}
		return selectedRestrictions;
	}

}
