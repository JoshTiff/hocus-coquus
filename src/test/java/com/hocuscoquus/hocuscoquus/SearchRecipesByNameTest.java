package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.handler.RecipeSearchHandler;
import com.hocuscoquus.hocuscoquus.model.RecipeRecord;
import com.hocuscoquus.hocuscoquus.service.RecipeSearchService;

class SearchRecipesByNameTest {

    private final RecipeSearchService searchService = mock(RecipeSearchService.class);
    private final RecipeSearchHandler handler = new RecipeSearchHandler(searchService, mock(), mock());

    // A blank name returns a bad request.
    @Test
    void blankNameReturnsBadRequest() {
        var response = handler.processSearchByNameRequest("   ");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(searchService);
    }

    // No matching recipes means the result list is empty.
    @Test
    void noMatchesReturnsEmptyList() {
        when(searchService.searchRecipesByName("Soup")).thenReturn(List.of());

        var response = handler.processSearchByNameRequest("Soup");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(List.of(), response.getBody());
    }

    // A matching recipe appears in the result list.
    @Test
    void matchReturnsRecipeInList() {
        Recipe soup = Recipe.builder().setRecipeName("Tomato Soup").setAccount(new Account()).build();
        when(searchService.searchRecipesByName("Soup")).thenReturn(List.of(soup));

        var response = handler.processSearchByNameRequest("Soup");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(List.of(RecipeRecord.getRecord(soup)), response.getBody());
    }
}
