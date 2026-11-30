package com.hocuscoquus.hocuscoquus.controller;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hocuscoquus.hocuscoquus.handler.RecipeSearchHandler;

@RestController
@RequestMapping("/api/recipe")
public class RecipeSearchController {

	private final RecipeSearchHandler recipeSearchHandler;
	public RecipeSearchController(RecipeSearchHandler recipeSearchHandler) {
		this.recipeSearchHandler = recipeSearchHandler;
	}

	@GetMapping("/search-by-name")
	public ResponseEntity<?> searchByName(@RequestParam("name") String name) {
		return recipeSearchHandler.processSearchByNameRequest(name);
	}
	
	/**
	 * Used to search recipes by ingredients
	 * @param ingredients - list of ingredients to search by 
	 * @param usePantry - indicates to use the user's ingredients (defaults true)
	 * @return list of recipes that match the user's query parameters
	 */
	@GetMapping("/search-by-ingredients")
	public ResponseEntity<?> searchByIngredients(
			@RequestParam(required = false) List<String> ingredients, 
			@RequestParam(defaultValue = "true") boolean usePantry) {
		return recipeSearchHandler.processSearchByIngredientsRequest(ingredients,usePantry);
	}

	/**
	 * Searches recipes that do not contain ingredients linked to a saved restriction.
	 *
	 * @param dietaryRestrictionIds optional restrictions to apply; if omitted, all of the
	 *        authenticated user's saved restrictions are applied
	 * @param dietaryRestrictionId legacy single-restriction query parameter
	 * @param page zero-based page number
	 * @param size page size, from 1 to 100
	 * @return matching recipes, or an error response if the user is unauthenticated,
	 *         has no restrictions, or selects a restriction they do not own
	 */
	@GetMapping("/search-by-dietary-restrictions")
	public ResponseEntity<?> searchByDietaryRestrictions(
			@RequestParam(required = false) List<Long> dietaryRestrictionIds,
			@RequestParam(required = false) Long dietaryRestrictionId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		if (page < 0 || size < 1 || size > 100
				|| (dietaryRestrictionIds != null && dietaryRestrictionId != null)) {
			return ResponseEntity.badRequest().build();
		}

		List<Long> selectedIds = dietaryRestrictionIds;
		if (selectedIds == null && dietaryRestrictionId != null) {
			selectedIds = List.of(dietaryRestrictionId);
		}
		return recipeSearchHandler.processSearchByDietaryRestrictionsRequest(
				selectedIds, PageRequest.of(page, size));
	}
	
	
}
