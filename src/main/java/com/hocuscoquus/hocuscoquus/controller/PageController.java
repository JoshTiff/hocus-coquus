package com.hocuscoquus.hocuscoquus.controller;

import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Reaction;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.model.IngredientCreateDto;
import com.hocuscoquus.hocuscoquus.service.AccountService;
import com.hocuscoquus.hocuscoquus.service.IngredientService;
import com.hocuscoquus.hocuscoquus.service.RecipeSearchService;
import com.hocuscoquus.hocuscoquus.service.RecipeService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.HashSet;
import java.util.Set;

@Controller
public class PageController {
	private static final int BROWSE_PAGE_SIZE = 9;
	private static final int LIKED_PAGE_SIZE = 6;

	private final RecipeService recipeService;
	private final RecipeSearchService recipeSearchService;
	private final AccountService accountService;
	private final IngredientService ingredientService;

	public PageController(
			RecipeService recipeService,
			RecipeSearchService recipeSearchService,
			AccountService accountService,
			IngredientService ingredientService) {
		this.recipeService = recipeService;
		this.recipeSearchService = recipeSearchService;
		this.accountService = accountService;
		this.ingredientService = ingredientService;
	}

	@GetMapping({ "/", "/index" })
	public String index(@AuthenticationPrincipal AccountDetails account, Model model) {
		model.addAttribute("isAuthenticated", account != null);
		model.addAttribute("availableIngredients", ingredientService.getAllIngredients());
		model.addAttribute("pantryIngredients", account == null
				? List.of()
				: accountService.getPantryIngredientsForAccount(account.getAccountId()));
		return "index";
	}

	@GetMapping("/signup")
	public String signup() {
		return "signup";
	}

	@GetMapping("/account")
	public String account(@AuthenticationPrincipal AccountDetails account, Model model) {
		model.addAttribute("accountInfo",
				accountService.getAccountByID(account.getAccountId()));
		model.addAttribute("dietaryRestrictions",
				accountService.getDietaryRestrictionsForAccount(account.getAccountId()));
		model.addAttribute("ingredients", ingredientService.getAllIngredients());
		return "account";
	}

	@GetMapping("/account/delete")
	public String deleteAccount() {
		return "account-delete";
	}

	@GetMapping("/account/liked")
	public String likedRecipes(
			@RequestParam(defaultValue = "0") int page,
			@AuthenticationPrincipal AccountDetails account,
			Model model) {
		if (page < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must not be negative");
		}

		PageRequest pageRequest = PageRequest.of(page, LIKED_PAGE_SIZE);
		Page<Recipe> recipes = recipeService.listLikedRecipes(
				account.getAccountId(), pageRequest);
		if (recipes.getTotalPages() > 0 && page >= recipes.getTotalPages()) {
			recipes = recipeService.listLikedRecipes(
					account.getAccountId(),
					PageRequest.of(recipes.getTotalPages() - 1, LIKED_PAGE_SIZE));
		}

		model.addAttribute("recipes", recipes);
		return "account-liked";
	}

	@GetMapping("/account/tagged")
	public String taggedRecipes() {
		return "account-tagged";
	}

	@GetMapping("/search")
	public String search(
			@RequestParam(required = false) String searchType,
			@RequestParam(required = false) List<Long> dietaryRestrictionIds,
			@RequestParam(defaultValue = "0") int page,
			@AuthenticationPrincipal AccountDetails account,
			Model model) {
		if (page < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must not be negative");
		}

		PageRequest pageRequest = PageRequest.of(page, BROWSE_PAGE_SIZE);
		Page<Recipe> recipes = Page.empty(pageRequest);
		List<DietaryRestriction> dietaryRestrictions = account == null
				? List.of()
				: accountService.getDietaryRestrictionsForAccount(account.getAccountId());
		String searchMessage = null;
		String searchMessageLink = null;
		String searchMessageLinkText = null;
		boolean dietarySearchActive = false;

		if (searchType == null || searchType.isBlank()) {
			searchMessage = "Choose a search type on Browse Recipes to search.";
			searchMessageLink = "BROWSE";
			searchMessageLinkText = "Browse recipes";
		} else if ("NAME".equals(searchType)) {
			searchMessage = "Name search is not available yet.";
		} else if ("INGREDIENTS".equals(searchType)) {
			if (account == null) {
				searchMessage = "You must be logged in to use ingredient search.";
				searchMessageLink = "LOGIN";
				searchMessageLinkText = "Log in";
			} else {
				searchMessage = "Ingredient search is not available yet.";
			}
		} else if ("DIETARY_RESTRICTION".equals(searchType)) {
			if (account == null) {
				searchMessage = "You must be logged in to use dietary restriction search.";
				searchMessageLink = "LOGIN";
				searchMessageLinkText = "Log in";
			} else if (dietaryRestrictions.isEmpty()) {
				searchMessage = "You must have at least one dietary restriction saved to your account.";
				searchMessageLink = "ACCOUNT";
				searchMessageLinkText = "Add dietary restrictions";
			} else {
				Set<Long> selectedIds = dietaryRestrictionIds == null
						? Set.of()
						: new HashSet<>(dietaryRestrictionIds);
				boolean includesUnownedRestriction = selectedIds.stream()
						.anyMatch(id -> id == null || dietaryRestrictions.stream()
								.noneMatch(restriction -> restriction.getDietaryRestrictionId() == id));
				if (includesUnownedRestriction) {
					searchMessage = "Choose dietary restrictions saved to your account.";
				} else {
					List<DietaryRestriction> appliedRestrictions = selectedIds.isEmpty()
							? dietaryRestrictions
							: dietaryRestrictions.stream()
									.filter(restriction -> selectedIds.contains(
											restriction.getDietaryRestrictionId()))
									.toList();
					recipes = recipeSearchService.searchRecipesByDietaryRestrictions(
							appliedRestrictions, pageRequest);
					dietarySearchActive = true;
				}
			}
		} else {
			searchMessage = "Select a valid search type.";
		}

		if (recipes.getTotalPages() > 0 && page >= recipes.getTotalPages()) {
			List<DietaryRestriction> appliedRestrictions = dietaryRestrictionIds == null
					|| dietaryRestrictionIds.isEmpty()
							? dietaryRestrictions
							: dietaryRestrictions.stream()
									.filter(restriction -> dietaryRestrictionIds.contains(
											restriction.getDietaryRestrictionId()))
									.toList();
			recipes = recipeSearchService.searchRecipesByDietaryRestrictions(
					appliedRestrictions,
					PageRequest.of(recipes.getTotalPages() - 1, BROWSE_PAGE_SIZE));
		}

		model.addAttribute("recipes", recipes);
		model.addAttribute("searchType", searchType);
		model.addAttribute("selectedRestrictionIds",
				dietaryRestrictionIds == null ? List.of() : dietaryRestrictionIds);
		model.addAttribute("dietarySearchActive", dietarySearchActive);
		model.addAttribute("searchMessage", searchMessage);
		model.addAttribute("searchMessageLink", searchMessageLink);
		model.addAttribute("searchMessageLinkText", searchMessageLinkText);
		return "search";
	}

	@GetMapping("/browse-recipes")
	public String browseRecipes(
			@RequestParam(defaultValue = "0") int page,
			@AuthenticationPrincipal AccountDetails account,
			Model model) {
		if (page < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must not be negative");
		}
		List<DietaryRestriction> dietaryRestrictions = account == null
				? List.of()
				: accountService.getDietaryRestrictionsForAccount(account.getAccountId());
		PageRequest pageRequest = PageRequest.of(page, BROWSE_PAGE_SIZE);
		Page<Recipe> recipes = recipeService.browseRecipes(pageRequest);

		if (recipes.getTotalPages() > 0 && page >= recipes.getTotalPages()) {
			recipes = recipeService.browseRecipes(
					PageRequest.of(recipes.getTotalPages() - 1, BROWSE_PAGE_SIZE));
		}
		model.addAttribute("recipes", recipes);
		model.addAttribute("dietaryRestrictions", dietaryRestrictions);
		model.addAttribute("selectedRestrictionIds", List.of());
		model.addAttribute("isAuthenticated", account != null);
		model.addAttribute("dietarySearchActive", false);
		return "browse-recipes";
	}

	@GetMapping("/recipe/{recipeId}")
	public String viewRecipe(@PathVariable long recipeId,
			@AuthenticationPrincipal AccountDetails account,
			Model model) {
		Recipe recipe = recipeService.getRecipeByID(
				recipeId, account == null ? null : account.getAccountId());
		addRecipeViewAttributes(model, recipe, account);
		return "view-recipe";
	}

	@GetMapping("/recipe/random")
	public String viewRandomRecipe(@AuthenticationPrincipal AccountDetails account,
			 Model model) {
		Recipe recipe = recipeService.getRandomRecipe(
				account == null ? null : account.getAccountId());
		addRecipeViewAttributes(model, recipe, account);
		return "view-recipe";
	}

	@GetMapping("/recipe/similarto/{recipeId}")
	public String viewRandomRecipe(@PathVariable long recipeId,
								   @AuthenticationPrincipal AccountDetails account,
								   Model model) {
		List<Recipe> similarRecipes = recipeService.getSimilarRecipes(
				recipeId, account == null ? null : account.getAccountId());
		Recipe recipe;
		if (!similarRecipes.isEmpty()) {
			recipe = similarRecipes.getFirst();
		} else {
			recipe = recipeService.getRecipeByID(recipeId,
					account == null ? null : account.getAccountId());
			model.addAttribute("fail", "No similar recipes found! How unique.");
		}
		addRecipeViewAttributes(model, recipe, account);
		return "view-recipe";
	}

	private void addRecipeViewAttributes(Model model, Recipe recipe, AccountDetails account) {
		model.addAttribute("recipe", recipe);
		model.addAttribute("recipeId", recipe.getRecipeId());
		model.addAttribute("reactionCounts", recipe.computeNumReactions());
		model.addAttribute("isRecipeOwner", account != null
				&& recipe.getAccount() != null
				&& account.getAccountId() == recipe.getAccount().getAccountId());
		String userReaction = null;
		if (account != null) {
			userReaction = recipe.getReactions().stream()
					.filter(reaction -> reaction.getAccount().getAccountId() == account.getAccountId())
					.map(Reaction::getReactionType)
					.map(Enum::name)
					.findFirst()
					.orElse(null);
		}
		model.addAttribute("userReaction", userReaction);
	}

	@GetMapping("/login")
	public String login() {
		return "login";
	}

	@GetMapping("/404")
	@ResponseStatus(HttpStatus.NOT_FOUND)
	public String notFound() {
		return "error/404";
	}

	@GetMapping("/calendar-create")
	public String createCalendar() {
		return "calendar-create";
	}
	
	@GetMapping("/ingredient-create")
	public String createIngredient(Model model) {
		model.addAttribute("ingredientCreateDto", new IngredientCreateDto());
		return "ingredient-create";
	}
}
