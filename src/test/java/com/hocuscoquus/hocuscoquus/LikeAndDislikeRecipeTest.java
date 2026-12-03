package com.hocuscoquus.hocuscoquus;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Reaction;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.model.ReactionType;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeIngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeRepository;
import com.hocuscoquus.hocuscoquus.service.IngredientService;
import com.hocuscoquus.hocuscoquus.service.RecipeService;

import jakarta.persistence.EntityManager;

@ExtendWith(MockitoExtension.class)
class LikeAndDislikeRecipeTest {

	private static final long RECIPE_ID = 10L;
	private static final long ACCOUNT_ID = 1L;

	@Mock
	private RecipeRepository recipeRepository;

	@Mock
	private IngredientRepository ingredientRepository;

	@Mock
	private RecipeIngredientRepository recipeIngredientRepository;

	@Mock
	private IngredientService ingredientService;

	@Mock
	private EntityManager entityManager;

	private RecipeService recipeService;
	private Recipe recipe;
	private Account account;

	@BeforeEach
	void setUp() {
		recipeService = new RecipeService(
				ingredientService,
				recipeRepository,
				recipeIngredientRepository,
				ingredientRepository);
		ReflectionTestUtils.setField(recipeService, "entityManager", entityManager);

		recipe = Recipe.builder().setRecipeName("Test recipe").build();
		account = new Account();
		account.setAccountId(ACCOUNT_ID);
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(
						new AccountDetails(account), null));
	}

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	// A new positive reaction is saved and included in the recipe's counts
	@Test
	void likesRecipeWhenAccountHasNoReaction() {
		when(recipeRepository.findByRecipeId(RECIPE_ID)).thenReturn(recipe);
		when(recipeRepository.findByRecipe_RecipeIdAndAccount_AccountId(RECIPE_ID, ACCOUNT_ID))
				.thenReturn(null);

		Map<ReactionType, Integer> counts =
				recipeService.addReactionToRecipe(RECIPE_ID, ReactionType.POSITIVE);

		assertEquals(Map.of(ReactionType.POSITIVE, 1, ReactionType.NEGATIVE, 0), counts);
		assertEquals(1, recipe.getReactions().size());
		Reaction reaction = recipe.getReactions().get(0);
		assertSame(recipe, reaction.getRecipe());
		assertSame(account, reaction.getAccount());
		assertEquals(ReactionType.POSITIVE, reaction.getReactionType());
		verify(entityManager).persist(reaction);
	}

	// A new negative reaction is saved and included in the recipe's counts
	@Test
	void dislikesRecipeWhenAccountHasNoReaction() {
		when(recipeRepository.findByRecipeId(RECIPE_ID)).thenReturn(recipe);
		when(recipeRepository.findByRecipe_RecipeIdAndAccount_AccountId(RECIPE_ID, ACCOUNT_ID))
				.thenReturn(null);

		Map<ReactionType, Integer> counts =
				recipeService.addReactionToRecipe(RECIPE_ID, ReactionType.NEGATIVE);

		assertEquals(Map.of(ReactionType.POSITIVE, 0, ReactionType.NEGATIVE, 1), counts);
		assertEquals(1, recipe.getReactions().size());
		assertEquals(ReactionType.NEGATIVE,
				recipe.getReactions().get(0).getReactionType());
		verify(entityManager).persist(recipe.getReactions().get(0));
	}

	// Changing a positive reaction to negative updates it without duplicating it
	@Test
	void changesExistingLikeToDislikeWithoutAddingAnotherReaction() {
		when(recipeRepository.findByRecipeId(RECIPE_ID)).thenReturn(recipe);
		Reaction reaction = reaction(ReactionType.POSITIVE);
		recipe.getReactions().add(reaction);
		when(recipeRepository.findByRecipe_RecipeIdAndAccount_AccountId(RECIPE_ID, ACCOUNT_ID))
				.thenReturn(reaction);

		Map<ReactionType, Integer> counts =
				recipeService.addReactionToRecipe(RECIPE_ID, ReactionType.NEGATIVE);

		assertEquals(Map.of(ReactionType.POSITIVE, 0, ReactionType.NEGATIVE, 1), counts);
		assertEquals(1, recipe.getReactions().size());
		assertEquals(ReactionType.NEGATIVE, reaction.getReactionType());
		verify(entityManager).persist(reaction);
	}

	// Removing an existing reaction deletes it and returns zero reaction counts
	@Test
	void removesExistingReactionFromRecipe() {
		when(recipeRepository.findByRecipeId(RECIPE_ID)).thenReturn(recipe);
		Reaction reaction = reaction(ReactionType.NEGATIVE);
		recipe.getReactions().add(reaction);
		when(recipeRepository.findByRecipe_RecipeIdAndAccount_AccountId(RECIPE_ID, ACCOUNT_ID))
				.thenReturn(reaction);

		Map<ReactionType, Integer> counts =
				recipeService.removeReactionFromRecipe(RECIPE_ID);

		assertEquals(Map.of(ReactionType.POSITIVE, 0, ReactionType.NEGATIVE, 0), counts);
		assertEquals(0, recipe.getReactions().size());
		verify(entityManager).remove(reaction);
	}

	// Removing a reaction that does not exist leaves the recipe unchanged
	@Test
	void removingReactionWhenAccountHasNoneLeavesRecipeUnchanged() {
		when(recipeRepository.findByRecipeId(RECIPE_ID)).thenReturn(recipe);
		when(recipeRepository.findByRecipe_RecipeIdAndAccount_AccountId(RECIPE_ID, ACCOUNT_ID))
				.thenReturn(null);

		Map<ReactionType, Integer> counts =
				recipeService.removeReactionFromRecipe(RECIPE_ID);

		assertEquals(Map.of(ReactionType.POSITIVE, 0, ReactionType.NEGATIVE, 0), counts);
		verify(entityManager, never()).remove(org.mockito.ArgumentMatchers.any());
	}

	// Both like and dislike operations return not found for a missing recipe
	@Test
	void likeAndDislikeOperationsRejectMissingRecipe() {
		when(recipeRepository.findByRecipeId(RECIPE_ID)).thenReturn(null);

		ResponseStatusException likeException = assertThrows(
				ResponseStatusException.class,
				() -> recipeService.addReactionToRecipe(RECIPE_ID, ReactionType.POSITIVE));
		ResponseStatusException dislikeException = assertThrows(
				ResponseStatusException.class,
				() -> recipeService.removeReactionFromRecipe(RECIPE_ID));

		assertEquals(HttpStatus.NOT_FOUND, likeException.getStatusCode());
		assertEquals(HttpStatus.NOT_FOUND, dislikeException.getStatusCode());
		verify(entityManager, never()).persist(org.mockito.ArgumentMatchers.any());
		verify(entityManager, never()).remove(org.mockito.ArgumentMatchers.any());
	}

	// Reaction counts include each positive and negative reaction on the recipe
	@Test
	void computesCountsForBothReactionTypes() {
		recipe.getReactions().add(reaction(ReactionType.POSITIVE));
		recipe.getReactions().add(reaction(ReactionType.POSITIVE));
		recipe.getReactions().add(reaction(ReactionType.NEGATIVE));

		assertEquals(Map.of(ReactionType.POSITIVE, 2, ReactionType.NEGATIVE, 1),
				recipe.computeNumReactions());
	}

	private Reaction reaction(ReactionType type) {
		Reaction reaction = new Reaction();
		reaction.setRecipe(recipe);
		reaction.setAccount(account);
		reaction.setReactionType(type);
		return reaction;
	}
}
