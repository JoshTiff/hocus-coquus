package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.hocuscoquus.hocuscoquus.controller.DietaryRestrictionController;
import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.model.DietaryRestrictionCreateRequest;
import com.hocuscoquus.hocuscoquus.model.DietaryRestrictionRecord;
import com.hocuscoquus.hocuscoquus.model.DietaryRestrictionUpdateRequest;
import com.hocuscoquus.hocuscoquus.service.AccountDietaryRestrictionService;

@ExtendWith(MockitoExtension.class)
class DietaryRestrictionControllerTest {

    @Mock
    private AccountDietaryRestrictionService dietaryRestrictionService;

    @InjectMocks
    private DietaryRestrictionController controller;

    @Test
    void create_passesRestrictionAndManualIngredientIdsToService() {
        // Ingredient IDs sent by the client are carried into the account service.
        Account account = new Account();
        account.setAccountId(17L);
        AccountDetails details = new AccountDetails(account);
        DietaryRestrictionCreateRequest request =
                new DietaryRestrictionCreateRequest(
                        "Peanut-Free", List.of(11L, 12L), List.of("Cashew"));
        when(dietaryRestrictionService.createDietaryRestriction(any(), any()))
                .thenAnswer(invocation -> {
                    DietaryRestriction restriction = new DietaryRestriction();
                    restriction.setDietaryRestrictionId(23L);
                    restriction.setDietaryRestrictionName("Peanut-Free");
                    Ingredient peanut = new Ingredient();
                    peanut.setIngredientId(11L);
                    peanut.setIngredientName("peanut");
                    Ingredient peanutButter = new Ingredient();
                    peanutButter.setIngredientId(12L);
                    peanutButter.setIngredientName("peanut butter");
                    Ingredient cashew = new Ingredient();
                    cashew.setIngredientId(13L);
                    cashew.setIngredientName("cashew");
                    restriction.setIngredients(List.of(peanut, peanutButter, cashew));
                    return restriction;
                });

        var response = controller.create(details, request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        DietaryRestrictionRecord body =
                assertInstanceOf(DietaryRestrictionRecord.class, response.getBody());
        assertEquals(23L, body.dietaryRestrictionId());
        assertEquals("peanut-free", body.dietaryRestrictionName());
        assertEquals(List.of(11L, 12L, 13L), body.ingredientIds());
        assertEquals(List.of("peanut", "peanut butter", "cashew"), body.ingredientNames());

        ArgumentCaptor<DietaryRestriction> restrictionCaptor =
                ArgumentCaptor.forClass(DietaryRestriction.class);
        verify(dietaryRestrictionService).createDietaryRestriction(
                restrictionCaptor.capture(), org.mockito.ArgumentMatchers.eq(List.of("Cashew")));
        assertEquals(
                List.of(11L, 12L),
                restrictionCaptor.getValue().getIngredients().stream()
                        .map(ingredient -> ingredient.getIngredientId())
                        .toList());
    }

    @Test
    void delete_returnsNotFoundWhenRestrictionIsMissingOrNotOwned() {
        // The controller hides both missing and other-account restrictions as not found.
        Account account = new Account();
        account.setAccountId(17L);
        when(dietaryRestrictionService.deleteDietaryRestriction(23L))
                .thenReturn(false);

        var response = controller.delete(new AccountDetails(account), 23L);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        verify(dietaryRestrictionService).deleteDietaryRestriction(23L);
    }

    @Test
    void update_passesExistingAndNewIngredientsAndReturnsUpdatedRestriction() {
        Account account = new Account();
        account.setAccountId(17L);
        DietaryRestrictionUpdateRequest request = new DietaryRestrictionUpdateRequest(
                "Nut-Free", List.of(11L), List.of("cashew"));
        when(dietaryRestrictionService.updateDietaryRestriction(
                org.mockito.ArgumentMatchers.eq(23L), any(), any()))
                .thenAnswer(invocation -> {
                    DietaryRestriction restriction = invocation.getArgument(1);
                    restriction.setDietaryRestrictionId(23L);
                    return restriction;
                });

        var response = controller.update(new AccountDetails(account), 23L, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        DietaryRestrictionRecord body =
                assertInstanceOf(DietaryRestrictionRecord.class, response.getBody());
        assertEquals("nut-free", body.dietaryRestrictionName());
        assertEquals(List.of(11L), body.ingredientIds());
        verify(dietaryRestrictionService).updateDietaryRestriction(
                org.mockito.ArgumentMatchers.eq(23L),
                any(),
                org.mockito.ArgumentMatchers.eq(List.of("cashew")));
    }

    @Test
    void update_returnsNotFoundWhenRestrictionIsNotOwned() {
        Account account = new Account();
        account.setAccountId(17L);
        when(dietaryRestrictionService.updateDietaryRestriction(
                org.mockito.ArgumentMatchers.eq(23L), any(), any()))
                .thenReturn(null);

        var response = controller.update(
                new AccountDetails(account),
                23L,
                new DietaryRestrictionUpdateRequest("Nut-Free", List.of(), List.of()));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void create_rejectsUnauthenticatedRequest() {
        var response = controller.create(
                null,
                new DietaryRestrictionCreateRequest("Peanut-Free", List.of(11L)));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(dietaryRestrictionService);
    }
}
