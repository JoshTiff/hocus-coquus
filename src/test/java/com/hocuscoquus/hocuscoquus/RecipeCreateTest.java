package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.entity.RecipeIngredient;
import com.hocuscoquus.hocuscoquus.model.RecipeCreateRequest;
import com.hocuscoquus.hocuscoquus.model.RecipeIngredientCreateRequest;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeRepository;
import com.hocuscoquus.hocuscoquus.service.IngredientService;
import com.hocuscoquus.hocuscoquus.service.RecipeService;


@ExtendWith(MockitoExtension.class)
class RecipeCreateTest {

	//account information
	private static final long ACCOUNT_ID = 1L;
	private Account account;
	
	//recipe information
	private static final String RECIPE_NAME = "name";
	private static final String RECIPE_DESCRIPTION = "desc";
	private static final String INSTRUCTIONS = "instructions";
	private static final String IMAGE = "image";
	
	//ingredient information
	private static final String INGREDIENT_NAME = "ingredient";
	private Ingredient ingredient;
	
	//recipe ingredient information
	private static final double RECIPE_INGREDIENT_QUANTITY = 1.00;
	private static final String RECIPE_INGREDIENT_MEASUREMENT = "measurement";
	
	//argument to createRecipe()
	private RecipeCreateRequest recipeRequest;
	private RecipeIngredientCreateRequest ingredientRequest;
	
	
	//mocks and service
	@Mock
	private RecipeRepository recipeRepository;
	@Mock
	private IngredientRepository ingredientRepository;
	@Mock
	private IngredientService ingredientService;
	
	@InjectMocks
	private RecipeService recipeService;

	@BeforeEach
	void setUp() {
	    account = new Account();
	    account.setAccountId(ACCOUNT_ID);

	    // deliberately messy input to exercise normalization
	    ingredientRequest = new RecipeIngredientCreateRequest("  Ingredient ", RECIPE_INGREDIENT_QUANTITY, RECIPE_INGREDIENT_MEASUREMENT);
	    recipeRequest = new RecipeCreateRequest(
	            RECIPE_NAME, RECIPE_DESCRIPTION, INSTRUCTIONS, IMAGE, List.of(ingredientRequest));

	    ingredient = new Ingredient();
	    ingredient.setIngredientName(INGREDIENT_NAME); // "ingredient"
	}

	@Test
	void testCreateRecipeWithExistingIngredientAndValidInformationWorks() {
	    when(ingredientRepository.findByIngredientName(INGREDIENT_NAME)).thenReturn(ingredient);
	    when(recipeRepository.save(any(Recipe.class))).thenAnswer(inv -> inv.getArgument(0));

	    Recipe response = recipeService.createRecipe(account, recipeRequest);

	    assertRecipeMatchesRequest(response);
	    assertSame(ingredient, response.getRecipeIngredients().getFirst().getIngredient());
	    verify(ingredientService, never()).createIngredient(any());
	}

	@Test
	void testCreateRecipeWithNonExistingIngredientAndValidInformationWorks() {
	    when(ingredientRepository.findByIngredientName(INGREDIENT_NAME)).thenReturn(null);
	    when(ingredientService.createIngredient(any(Ingredient.class))).thenAnswer(inv -> inv.getArgument(0));
	    when(recipeRepository.save(any(Recipe.class))).thenAnswer(inv -> inv.getArgument(0));

	    Recipe response = recipeService.createRecipe(account, recipeRequest);

	    assertRecipeMatchesRequest(response);
	    assertEquals(INGREDIENT_NAME, response.getRecipeIngredients().getFirst().getIngredient().getIngredientName());

	    ArgumentCaptor<Ingredient> captor = ArgumentCaptor.forClass(Ingredient.class);
	    verify(ingredientService).createIngredient(captor.capture());
	    assertEquals(INGREDIENT_NAME, captor.getValue().getIngredientName());
	}
	
	@Test
	void testCreateRecipeWithNoIngredientsSavesRecipeWithEmptyIngredientList() {
	    RecipeCreateRequest emptyRequest = new RecipeCreateRequest(
	            RECIPE_NAME, RECIPE_DESCRIPTION, INSTRUCTIONS, IMAGE, List.of());
	    when(recipeRepository.save(any(Recipe.class))).thenAnswer(inv -> inv.getArgument(0));

	    Recipe response = recipeService.createRecipe(account, emptyRequest);

	    assertSame(account, response.getAccount());
	    assertEquals(RECIPE_NAME, response.getRecipeName());
	    assertTrue(response.getRecipeIngredients().isEmpty());
	    verifyNoInteractions(ingredientRepository, ingredientService);
	}
	
	@Test
	void testCreateRecipeWithExistingAndNewIngredientsAddsBoth() {
	    // second ingredient: messy input, normalizes to "new item", does not exist yet
	    String newIngredientName = "new ingredient";
	    double newQuantity = 2.50;
	    String newMeasurement = "cups";
	    RecipeIngredientCreateRequest newIngredientRequest =
	            new RecipeIngredientCreateRequest(" New INGREDIENT ", newQuantity, newMeasurement);

	    RecipeCreateRequest mixedRequest = new RecipeCreateRequest(
	            RECIPE_NAME, RECIPE_DESCRIPTION, INSTRUCTIONS, IMAGE,
	            List.of(ingredientRequest, newIngredientRequest));

	    when(ingredientRepository.findByIngredientName(INGREDIENT_NAME)).thenReturn(ingredient);
	    when(ingredientRepository.findByIngredientName(newIngredientName)).thenReturn(null);
	    when(ingredientService.createIngredient(any(Ingredient.class))).thenAnswer(inv -> inv.getArgument(0));
	    when(recipeRepository.save(any(Recipe.class))).thenAnswer(inv -> inv.getArgument(0));

	    Recipe response = recipeService.createRecipe(account, mixedRequest);

	    assertSame(account, response.getAccount());
	    assertEquals(2, response.getRecipeIngredients().size());

	    // first: existing ingredient is reused, not recreated
	    RecipeIngredient first = response.getRecipeIngredients().get(0);
	    assertSame(ingredient, first.getIngredient());
	    assertEquals(RECIPE_INGREDIENT_QUANTITY, first.getQuantity());
	    assertEquals(RECIPE_INGREDIENT_MEASUREMENT, first.getMeasurement());
	    assertSame(response, first.getRecipe());

	    // second: new ingredient is created with the normalized name
	    RecipeIngredient second = response.getRecipeIngredients().get(1);
	    assertEquals(newIngredientName, second.getIngredient().getIngredientName());
	    assertEquals(newQuantity, second.getQuantity());
	    assertEquals(newMeasurement, second.getMeasurement());
	    assertSame(response, second.getRecipe());

	    // createIngredient is called exactly once, and only for the new ingredient
	    ArgumentCaptor<Ingredient> captor = ArgumentCaptor.forClass(Ingredient.class);
	    verify(ingredientService, times(1)).createIngredient(captor.capture());
	    assertEquals(newIngredientName, captor.getValue().getIngredientName());
	}

	private void assertRecipeMatchesRequest(Recipe response) {
	    assertSame(account, response.getAccount());
	    assertEquals(recipeRequest.recipeName(), response.getRecipeName());
	    assertEquals(recipeRequest.recipeDescription(), response.getRecipeDescription());
	    assertEquals(recipeRequest.instructions(), response.getInstructions());
	    assertEquals(recipeRequest.image(), response.getImage());

	    assertEquals(1, response.getRecipeIngredients().size());
	    RecipeIngredient ri = response.getRecipeIngredients().getFirst();
	    assertEquals(ingredientRequest.quantity(), ri.getQuantity());
	    assertEquals(ingredientRequest.measurement(), ri.getMeasurement());
	    assertSame(response, ri.getRecipe());
	}	
}
