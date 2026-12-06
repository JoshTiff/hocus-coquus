package com.hocuscoquus.hocuscoquus.controller;

import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.entity.Reaction;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.model.IngredientCreateDto;
import com.hocuscoquus.hocuscoquus.service.AccountService;
import com.hocuscoquus.hocuscoquus.service.IngredientService;
import com.hocuscoquus.hocuscoquus.service.RecipeSearchService;
import com.hocuscoquus.hocuscoquus.service.RecipeService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
	public String taggedRecipes(@AuthenticationPrincipal AccountDetails account, Model model) {
		model.addAttribute("tags", recipeService.getRecipeTagsByAccount(account.getAccountId()));
		return "account-tagged";
	}

	@GetMapping("/account/tagged/{recipeTagId}")
	public String taggedRecipesByTag(@PathVariable long recipeTagId,
			@AuthenticationPrincipal AccountDetails account,
			Model model) {
		try {
			model.addAttribute("tag", recipeService.getRecipeTag(account.getAccountId(), recipeTagId));
		} catch (IllegalArgumentException ex) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage());
		}
		return "account-tagged-recipes";
	}

	@GetMapping("/search")
	public String search(
			@RequestParam MultiValueMap<String, String> params,
			@RequestParam(required = false) String searchType,
			@RequestParam(defaultValue = "") String query,
			@RequestParam(defaultValue = "false") boolean usePantry,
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
			if (query.isBlank()) {
				searchMessage = "Enter a recipe name to search.";
			} else {
				String name = query.strip();
				recipes = new PageImpl<>(recipeSearchService.searchRecipesByName(name));
				model.addAttribute("searchQuery", name);
			}
		} else if ("INGREDIENTS".equals(searchType)) {
			List<Ingredient> ingredients = new ArrayList<>();
			List<String> names = new ArrayList<>(Arrays.asList(query.split(",")));
			if (usePantry) {
				if (account == null) {
					names.addAll(params.getOrDefault("ingredient", List.of()));
				} else {
					ingredients.addAll(accountService.getPantryIngredientsForAccount(account.getAccountId()));
				}
			}
			names.removeIf(String::isBlank);
			for (String name : names) {
				ingredientService.findIngredientByName(name).ifPresent(ingredients::add);
			}
			if (!ingredients.isEmpty()) {
				recipes = new PageImpl<>(recipeSearchService.searchRecipesByIngredients(ingredients));
			} else if (names.isEmpty()) {
				searchMessage = "Enter ingredients or include a pantry with ingredients to search.";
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
				try {
					recipes = recipeSearchService.searchRecipesByDietaryRestrictions(
							dietaryRestrictions, dietaryRestrictionIds, pageRequest);
					dietarySearchActive = true;
				} catch (IllegalArgumentException ex) {
					searchMessage = "Choose dietary restrictions saved to your account.";
				}
			}
		} else {
			searchMessage = "Select a valid search type.";
		}

		if (dietarySearchActive && recipes.getTotalPages() > 0 && page >= recipes.getTotalPages()) {
			recipes = recipeSearchService.searchRecipesByDietaryRestrictions(
					dietaryRestrictions, dietaryRestrictionIds,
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

	@GetMapping("/recipe/create")
	public String createRecipe() {
		return "create-recipe";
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
		model.addAttribute("accountTags", account == null
				? List.of()
				: recipeService.getRecipeTagsByAccount(account.getAccountId()));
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
