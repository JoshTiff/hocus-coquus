package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.model.ReactionType;
import com.hocuscoquus.hocuscoquus.repository.RecipeRepository;
import com.hocuscoquus.hocuscoquus.service.RecipeSearchService;

@ExtendWith(MockitoExtension.class)
class RecipeSearchServiceTest {

    @Mock
    private RecipeRepository recipeRepository;

    @Test
    void searchByDietaryRestrictions_appliesMultipleOwnedSelectionsToRequestedPage() {
        RecipeSearchService service = new RecipeSearchService(recipeRepository);
        DietaryRestriction peanutFree = restriction(11L);
        DietaryRestriction dairyFree = restriction(12L);
        DietaryRestriction glutenFree = restriction(13L);
        List<DietaryRestriction> ownedRestrictions =
                List.of(peanutFree, dairyFree, glutenFree);
        List<DietaryRestriction> selectedRestrictions = List.of(peanutFree, dairyFree);
        PageRequest pageable = PageRequest.of(2, 5);
        Page<Recipe> expected = new PageImpl<>(List.of(), pageable, 12);
        when(recipeRepository.findPageRecipesWithoutDietaryRestrictions(
                selectedRestrictions, ReactionType.POSITIVE, pageable))
                .thenReturn(expected);

        service.searchRecipesByDietaryRestrictions(
                ownedRestrictions, List.of(12L, 11L), pageable);

        verify(recipeRepository).findPageRecipesWithoutDietaryRestrictions(
                selectedRestrictions, ReactionType.POSITIVE, pageable);
    }

    @Test
    void searchByDietaryRestrictions_withoutSelectionsUsesAllSavedRestrictions() {
        RecipeSearchService service = new RecipeSearchService(recipeRepository);
        List<DietaryRestriction> ownedRestrictions =
                List.of(restriction(11L), restriction(12L));
        PageRequest pageable = PageRequest.of(0, 20);
        when(recipeRepository.findPageRecipesWithoutDietaryRestrictions(
                ownedRestrictions, ReactionType.POSITIVE, pageable))
                .thenReturn(Page.empty(pageable));

        service.searchRecipesByDietaryRestrictions(
                ownedRestrictions, List.of(), pageable);

        verify(recipeRepository).findPageRecipesWithoutDietaryRestrictions(
                ownedRestrictions, ReactionType.POSITIVE, pageable);
    }

    @Test
    void searchByDietaryRestrictions_rejectsUnownedSelectionBeforeQuerying() {
        RecipeSearchService service = new RecipeSearchService(recipeRepository);
        List<DietaryRestriction> ownedRestrictions = List.of(restriction(11L));

        assertThrows(IllegalArgumentException.class,
                () -> service.searchRecipesByDietaryRestrictions(
                        ownedRestrictions, List.of(99L), PageRequest.of(0, 20)));

        verify(recipeRepository, never()).findPageRecipesWithoutDietaryRestrictions(
                org.mockito.ArgumentMatchers.anyList(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    private DietaryRestriction restriction(long id) {
        DietaryRestriction restriction = new DietaryRestriction();
        restriction.setDietaryRestrictionId(id);
        return restriction;
    }
}
