package com.hocuscoquus.hocuscoquus;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doReturn;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.hocuscoquus.hocuscoquus.config.SecurityConfig;
import com.hocuscoquus.hocuscoquus.controller.RecipeSearchController;
import com.hocuscoquus.hocuscoquus.handler.RecipeSearchHandler;

@WebMvcTest(RecipeSearchController.class)
@Import(SecurityConfig.class)
class RecipeSearchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecipeSearchHandler recipeSearchHandler;

    @Test
    void searchByIngredients_allowsUnauthenticatedRequests() throws Exception {
        doReturn(ResponseEntity.ok().build())
                .when(recipeSearchHandler)
                .processSearchByIngredientsRequest(List.of("tomato"), true);

        mockMvc.perform(get("/api/recipe/search-by-ingredients")
                .param("ingredients", "tomato"))
                .andExpect(status().isOk());

        verify(recipeSearchHandler)
                .processSearchByIngredientsRequest(List.of("tomato"), true);
    }

    @Test
    void searchByDietaryRestrictions_acceptsMultipleSelectionsAndPagination() throws Exception {
        PageRequest pageable = PageRequest.of(2, 5);
        doReturn(ResponseEntity.ok().build())
                .when(recipeSearchHandler)
                .processSearchByDietaryRestrictionsRequest(List.of(11L, 12L), pageable);

        mockMvc.perform(get("/api/recipe/search-by-dietary-restrictions")
                .with(user("test@example.com"))
                .param("dietaryRestrictionIds", "11", "12")
                .param("page", "2")
                .param("size", "5"))
                .andExpect(status().isOk());

        verify(recipeSearchHandler).processSearchByDietaryRestrictionsRequest(
                List.of(11L, 12L), pageable);
    }

    @Test
    void searchByDietaryRestrictions_rejectsInvalidPageSize() throws Exception {
        mockMvc.perform(get("/api/recipe/search-by-dietary-restrictions")
                .with(user("test@example.com"))
                .param("page", "0")
                .param("size", "101"))
                .andExpect(status().isBadRequest());

        verify(recipeSearchHandler, never())
                .processSearchByDietaryRestrictionsRequest(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }
}
