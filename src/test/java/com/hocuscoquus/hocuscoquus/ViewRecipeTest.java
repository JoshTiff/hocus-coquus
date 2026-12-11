package com.hocuscoquus.hocuscoquus;

import com.hocuscoquus.hocuscoquus.entity.*;
import com.hocuscoquus.hocuscoquus.model.AccountUpdateRequest;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeRepository;
import com.hocuscoquus.hocuscoquus.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class ViewRecipeTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    RecipeRepository recipeRepository;

    @Autowired
    IngredientRepository ingredientRepository;

    @Autowired
    AccountService accountService;

    Account account;
    String accountEmail;
    final String accountPassword = "storedHash";

    Long recipeID = null;
    final String recipeName = "Cheese Hot Dish";
    final String recipeDescription = "A hot dish primarily composed of cheese.";
    final String recipeInstructions = "Place cheese whiz in pan. Cook at 450 degrees Fahrenheit for ten minutes.";

    @BeforeEach
    void before() {
        accountEmail = "view-recipe-" + UUID.randomUUID() + "@example.com";
        account = accountService.createAccount("Test", accountEmail, accountPassword);
        Recipe recipe = Recipe.builder()
                .setRecipeName(recipeName)
                .setRecipeDescription(recipeDescription)
                .setInstructions(recipeInstructions)
                .setAccount(account)
                .build();
        recipe = recipeRepository.save(recipe);
        recipeID = recipe.getRecipeId();
    }

    @Test
    void viewRecipeWithAPIAndNoAccount() throws Exception {
        mockMvc.perform(get("/api/recipe/view-recipe/" + recipeID).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(recipeID))
                .andExpect(jsonPath("$.description").value(recipeDescription))
                .andExpect(jsonPath("$.instructions").value(recipeInstructions))
                .andExpect(jsonPath("$.accountId").value(account.getAccountId()));
    }

    @Test
    void viewRecipeWithAPIAndAccount() throws Exception {
        mockMvc.perform(get("/api/recipe/view-recipe/" + recipeID).with(csrf()).with(user(new AccountDetails(account))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(recipeID))
                .andExpect(jsonPath("$.description").value(recipeDescription))
                .andExpect(jsonPath("$.instructions").value(recipeInstructions))
                .andExpect(jsonPath("$.accountId").value(account.getAccountId()));
    }

    @Test
    void viewRecipe() throws Exception {
        mockMvc.perform(get("/recipe/" + recipeID).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("recipe"))
                .andExpect(model().attributeHasNoErrors("recipe"));
    }

    @Test
    void editRecipeButtonIsShownOnlyToRecipeOwner() throws Exception {
        mockMvc.perform(get("/recipe/" + recipeID).with(user(new AccountDetails(account))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("recipe-edit-button")));

        Account otherAccount = accountService.createAccount(
                "Other",
                "view-recipe-other-" + UUID.randomUUID() + "@example.com",
                accountPassword);
        mockMvc.perform(get("/recipe/" + recipeID).with(user(new AccountDetails(otherAccount))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("recipe-edit-button"))));
    }

    @Test
    void homePageBrowseRecipesLinksUseBrowseRoute() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/browse-recipes\"")));
    }

    @Test
    void guestNavbarHidesAccountAndCalendarOnBrowseAndLoginPages() throws Exception {
        mockMvc.perform(get("/browse-recipes"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("href=\"/account\""))))
                .andExpect(content().string(not(containsString("href=\"/calendar\""))));

        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("href=\"/account\""))))
                .andExpect(content().string(not(containsString("href=\"/calendar\""))));
    }

    @Test
    void homePageDisplaysTheAuthenticatedUsersPantry() throws Exception {
        Ingredient ingredient = new Ingredient();
        ingredient.setIngredientName("home-pantry-" + account.getAccountId());
        ingredient = ingredientRepository.save(ingredient);
        assertTrue(accountService.updateAccount(
                account.getAccountId(),
                new AccountUpdateRequest(null, null, List.of(ingredient.getIngredientId()), null)));

        mockMvc.perform(get("/").with(user(new AccountDetails(account))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(ingredient.getIngredientName())))
                .andExpect(content().string(containsString(
                        "<li data-ingredient-id=\"" + ingredient.getIngredientId() + "\">")));
    }

    @Test
    void accountPageDisplaysTheAuthenticatedUsersProfile() throws Exception {
        mockMvc.perform(get("/account").with(user(new AccountDetails(account))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Test\"")))
                .andExpect(content().string(containsString("value=\"" + accountEmail + "\"")))
                .andExpect(content().string(containsString("readonly")))
                .andExpect(content().string(not(containsString("John Doe"))))
                .andExpect(content().string(not(containsString("passwordplaceholder"))))
                .andExpect(content().string(not(containsString(account.getPassword()))));
    }

    @Test
    void guestHomePageShowsTemporaryPantryMessageAndNoSavedPlaceholders() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Your guest pantry is temporary and will clear when you exit the application or log in.")))
                .andExpect(content().string(not(containsString("<li data-ingredient-id="))));
    }

    @Test
    void guestCanLoadStaticJavaScriptAssets() throws Exception {
        mockMvc.perform(get("/js/index.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("pantry-form")));
    }

    @Test
    void successfulLoginRedirectsToTheHomePage() throws Exception {
        mockMvc.perform(post("/login")
                        .param("email", account.getEmail())
                        .param("password", accountPassword))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/index"));
    }
}
