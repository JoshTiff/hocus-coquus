package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.ResponseEntity;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.handler.RecipeSearchHandler;
import com.hocuscoquus.hocuscoquus.model.RecipeRecord;
import com.hocuscoquus.hocuscoquus.service.AccountService;
import com.hocuscoquus.hocuscoquus.service.IngredientService;
import com.hocuscoquus.hocuscoquus.service.RecipeSearchService;

@ExtendWith(MockitoExtension.class)
class RecipeSearchHandlerTest {
    private static final PageRequest FIRST_PAGE = PageRequest.of(0, 20);

	private Account account; 
		
    @Mock
    private RecipeSearchService recipeSearchService;

    @Mock
    private IngredientService ingredientService;

    @Mock
    private AccountService accountService;

    private RecipeSearchHandler handler;
    private AccountDetails accountDetails;

    @BeforeEach
    void setUp() {
        handler = new RecipeSearchHandler(
                recipeSearchService, ingredientService, accountService);

        account = new Account();
        account.setAccountId(17L);
        accountDetails = new AccountDetails(account);
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken(accountDetails, null, "ROLE_USER"));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    
    //Search By Ingredient Tests
    @Test
    void processSearchByIngredientsRequest_withPantryDisabledAndNullRequestReturnsBadRequest() {
    	ResponseEntity<?> response = 
    			handler.processSearchByIngredientsRequest(null, false);
    	
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(accountService);
        verifyNoInteractions(ingredientService);
        verifyNoInteractions(recipeSearchService);
    }
    
    @Test
    void processSearchByIngredientsRequest_withPantryDisabledAndEmptyRequestReturnsBadRequest() {
    	ResponseEntity<?> response = 
    			handler.processSearchByIngredientsRequest(List.of(), false);
    	
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(accountService);
        verifyNoInteractions(ingredientService);
        verifyNoInteractions(recipeSearchService);
    }

    @Test
    void processSearchByIngredientsRequest_withPantryEnabledAndAnonymousUserAndRequestedIngredientSearchesNormally() {
        authenticateAnonymously();
        Ingredient requested = ingredient("apple");

        when(ingredientService.getIngredientByName("apple")).thenReturn(requested);
        when(recipeSearchService.searchRecipesByIngredients(List.of(requested)))
                .thenReturn(List.of(recipe()));

        ResponseEntity<?> response =
                handler.processSearchByIngredientsRequest(List.of("apple"), true);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verifyNoInteractions(accountService);
        verify(recipeSearchService).searchRecipesByIngredients(List.of(requested));
    }
    
    @Test
    void processSearchByIngredientsRequest_withPantryEnabledAndNoUserAndNullRequestReturnsBadRequest() {
        authenticateAnonymously(); // replaces the logged-in user from setUp()

        ResponseEntity<?> response = handler.processSearchByIngredientsRequest(null, true);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(accountService, ingredientService, recipeSearchService);
    }
    
    @Test
    void processSearchByIngredientsRequest_withPantryEnabledAndAuthenticatedUserAndNullRequestUsesPantryIngredientsOnly() {
    	String iName = "salt";
        Ingredient pantryItem = ingredient(iName);
        account.setIngredients(List.of(pantryItem));

        when(accountService.getAccountByID(account.getAccountId())).thenReturn(account);
        when(recipeSearchService.searchRecipesByIngredients(anyList())).thenReturn(List.of(recipe()));

        ResponseEntity<?> response = handler.processSearchByIngredientsRequest(null, true);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verifyNoInteractions(ingredientService);
        verify(recipeSearchService).searchRecipesByIngredients(List.of(pantryItem));
    }
    
    @Test
    void processSearchByIngredientsRequest_withPantryEnabledAndAuthenticatedUserAndRequestUsesPantryAndRequestedIngredients() {
    	String iName1 = "salt";
    	String iName2 = "apple";
   
        Ingredient pantryItem = ingredient(iName1);
        Ingredient requested = ingredient(iName2);
        account.setIngredients(List.of(pantryItem));

        when(accountService.getAccountByID(account.getAccountId())).thenReturn(account);
        when(ingredientService.getIngredientByName(iName2)).thenReturn(requested);
        when(recipeSearchService.searchRecipesByIngredients(anyList())).thenReturn(List.of(recipe()));

        ResponseEntity<?> response = handler.processSearchByIngredientsRequest(List.of(iName2), true);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(recipeSearchService).searchRecipesByIngredients(List.of(pantryItem, requested));
    }
    
    @Test
    void processSearchByIngredientsRequest_withValidIngredientsAndNoMatchingRecipesReturnsNoRecipes() {
    	String iName = "apple";
    	
        when(ingredientService.getIngredientByName(iName)).thenReturn(ingredient(iName));
        when(recipeSearchService.searchRecipesByIngredients(anyList())).thenReturn(List.of());

        ResponseEntity<?> response = handler.processSearchByIngredientsRequest(List.of(iName), false);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("No recipes found with those ingredients", response.getBody());
    }
    
    @Test
    void processSearchByIngredientsRequest_withValidIngredientsAndMatchingRecipesReturnsRecipeList() {
    	String iName = "apple";
        Recipe r1 = recipe();
        RecipeRecord rr1 = RecipeRecord.getRecord(r1);

        when(ingredientService.getIngredientByName(iName)).thenReturn(ingredient(iName));
        when(recipeSearchService.searchRecipesByIngredients(anyList())).thenReturn(List.of(r1));

        ResponseEntity<?> response = handler.processSearchByIngredientsRequest(List.of(iName), false);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(List.of(rr1), response.getBody());
    }
    
    @Test
    void processSearchByIngredientsRequest_withNonExistingIngredientReturnsNotFound() {
    	String iName = "bad apple";
        when(ingredientService.getIngredientByName(iName))
                .thenThrow(new RuntimeException("Ingredient not found"));

        ResponseEntity<?> response =
                handler.processSearchByIngredientsRequest(List.of(iName), false);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("Ingredient not found", response.getBody());
        verifyNoInteractions(accountService, recipeSearchService);
    }
    
    
    //Search By Dietary Restrictions Tests
    @Test
    void searchByDietaryRestrictions_withoutSavedRestrictionsReturnsBadRequest() {
        // An account must save at least one restriction before using this search.
        when(accountService.getDietaryRestrictionsForAccount(17L))
                .thenReturn(List.of());

        ResponseEntity<?> response =
                handler.processSearchByDietaryRestrictionsRequest(null, FIRST_PAGE);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(recipeSearchService);
    }

    @Test
    void searchByDietaryRestrictions_searchesUsingAccountRestrictions() {
        DietaryRestriction restriction = new DietaryRestriction();
        restriction.setDietaryRestrictionName("Peanut");
        restriction.setDietaryRestrictionId(23L);
        when(accountService.getDietaryRestrictionsForAccount(17L))
                .thenReturn(List.of(restriction));
        when(recipeSearchService.searchRecipesByDietaryRestrictions(
                List.of(restriction), null, FIRST_PAGE))
                .thenReturn(new PageImpl<>(List.of(), FIRST_PAGE, 0));

        ResponseEntity<?> response =
                handler.processSearchByDietaryRestrictionsRequest(null, FIRST_PAGE);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(0, ((Page<?>) response.getBody()).getTotalElements());
        verify(recipeSearchService).searchRecipesByDietaryRestrictions(
                List.of(restriction), null, FIRST_PAGE);
    }

    @Test
    void searchByDietaryRestrictions_usesSelectedAccountRestrictionsAndPage() {
        // Supplying an ID applies only that account-owned restriction to the search.
        DietaryRestriction peanutFree = new DietaryRestriction();
        peanutFree.setDietaryRestrictionId(23L);
        peanutFree.setDietaryRestrictionName("Peanut-Free");
        DietaryRestriction dairyFree = new DietaryRestriction();
        dairyFree.setDietaryRestrictionId(24L);
        dairyFree.setDietaryRestrictionName("Dairy-Free");
        Account account = accountDetails.getAccount();
        Recipe firstRecipe = Recipe.builder()
                .setRecipeName("Vegetable soup")
                .setAccount(account)
                .build();
        Recipe secondRecipe = Recipe.builder()
                .setRecipeName("Fruit salad")
                .setAccount(account)
                .build();
        when(accountService.getDietaryRestrictionsForAccount(17L))
                .thenReturn(List.of(peanutFree, dairyFree));
        PageRequest requestedPage = PageRequest.of(1, 1);
        when(recipeSearchService.searchRecipesByDietaryRestrictions(
                List.of(peanutFree, dairyFree), List.of(23L, 24L), requestedPage))
                .thenReturn(new PageImpl<>(
                        List.of(firstRecipe), requestedPage, 2));

        ResponseEntity<?> response =
                handler.processSearchByDietaryRestrictionsRequest(
                        List.of(23L, 24L), requestedPage);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(1, ((Page<?>) response.getBody()).getContent().size());
        assertEquals(2, ((Page<?>) response.getBody()).getTotalElements());
        verify(recipeSearchService).searchRecipesByDietaryRestrictions(
                List.of(peanutFree, dairyFree), List.of(23L, 24L), requestedPage);
    }

    @Test
    void searchByDietaryRestrictions_cannotSelectAnotherAccountsRestriction() {
        DietaryRestriction peanutFree = new DietaryRestriction();
        peanutFree.setDietaryRestrictionId(23L);
        when(accountService.getDietaryRestrictionsForAccount(17L))
                .thenReturn(List.of(peanutFree));
        when(recipeSearchService.searchRecipesByDietaryRestrictions(
                List.of(peanutFree), List.of(99L), FIRST_PAGE))
                .thenThrow(new IllegalArgumentException("Unowned restriction"));

        ResponseEntity<?> response =
                handler.processSearchByDietaryRestrictionsRequest(
                        List.of(99L), FIRST_PAGE);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        verify(recipeSearchService).searchRecipesByDietaryRestrictions(
                List.of(peanutFree), List.of(99L), FIRST_PAGE);
    }

    @Test
    void searchByDietaryRestrictions_withoutAuthenticatedAccountReturnsUnauthorized() {
        // Anonymous callers cannot read or search using account restrictions.
        SecurityContextHolder.clearContext();

        ResponseEntity<?> response =
                handler.processSearchByDietaryRestrictionsRequest(null, FIRST_PAGE);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(accountService, recipeSearchService);
    }
    
    
    //helpers
    void authenticateAnonymously() {
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(new AnonymousAuthenticationToken(
                "key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        SecurityContextHolder.setContext(ctx);
    }
    
    Ingredient ingredient(String name) {
    	Ingredient i = new Ingredient();
    	i.setIngredientName(name);
    	return i;
    }
    
    Recipe recipe() {
        return Recipe.builder()
                .setRecipeName("name")
                .setRecipeDescription("desc")
                .setInstructions("instructions")
                .setImage("image")
                .setRecipeIngredients(new ArrayList<>())
                .setAccount(account)
                .build();
    }
}
