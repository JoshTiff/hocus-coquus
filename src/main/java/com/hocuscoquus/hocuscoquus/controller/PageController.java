package com.hocuscoquus.hocuscoquus.controller;

import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Reaction;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.model.IngredientCreateDto;
import com.hocuscoquus.hocuscoquus.service.RecipeService;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Controller
public class PageController {
	private final RecipeService recipeService;

	public PageController(RecipeService recipeService) {
		this.recipeService = recipeService;
	}

	@GetMapping({ "/", "/index" })
	public String index() {
		return "index";
	}

	@GetMapping("/signup")
	public String signup() {
		return "signup";
	}

	@GetMapping("/account")
	public String account() {
		return "account";
	}

	@GetMapping("/account/delete")
	public String deleteAccount() {
		return "account-delete";
	}

	@GetMapping("/account/liked")
	public String likedRecipes() {
		return "account-liked";
	}

	@GetMapping("/account/tagged")
	public String taggedRecipes() {
		return "account-tagged";
	}

	@GetMapping("/search")
	public String search() {
		return "search";
	}

	@GetMapping("/browse-recipes")
	public String browseRecipes(@RequestParam(defaultValue = "0") int page, Model model) {
		if (page < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must not be negative");
		}
		Page<Recipe> recipes = recipeService.browseRecipes(page);
		if (recipes.getTotalPages() > 0 && page >= recipes.getTotalPages()) {
			return "redirect:/browse-recipes?page=" + (recipes.getTotalPages() - 1);
		}
		model.addAttribute("recipes", recipes);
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
