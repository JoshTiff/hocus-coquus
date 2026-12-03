package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.entity.RecipeNote;
import com.hocuscoquus.hocuscoquus.model.RecipeNoteCreateRequest;
import com.hocuscoquus.hocuscoquus.service.AccountService;
import com.hocuscoquus.hocuscoquus.service.RecipeService;

import jakarta.persistence.EntityManager;

@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Transactional
class DeleteRecipeNoteTest {

    @Autowired private AccountService accountService;
    @Autowired private RecipeService recipeService;
    @Autowired private EntityManager entityManager;

    private long ownerId;
    private long noteId;

    private Account createAccount() {
        return accountService.createAccount("Tester", UUID.randomUUID() + "@example.com", "password");
    }

    @BeforeEach
    void saveNote() {
        Account owner = createAccount();
        Recipe recipe = Recipe.builder().setRecipeName("Soup").setAccount(owner).build();
        entityManager.persist(recipe);
        ownerId = owner.getAccountId();
        noteId = recipeService.addRecipeNote(ownerId,
                new RecipeNoteCreateRequest(recipe.getRecipeId(), "Add garlic")).getRecipeNoteId();
    }

    // The owner deletes their note successfully.
    @Test
    void ownerDeletesNote() {
        recipeService.removeRecipeNote(ownerId, noteId);

        entityManager.clear();
        assertNull(entityManager.find(RecipeNote.class, noteId));
    }

    // Another account gets a 404 and the note stays saved.
    @Test
    void differentAccountGetsNotFoundAndNoteRemains() {
        long otherAccountId = createAccount().getAccountId();
        var error = assertThrows(ResponseStatusException.class,
                () -> recipeService.removeRecipeNote(otherAccountId, noteId));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        entityManager.clear();
        assertNotNull(entityManager.find(RecipeNote.class, noteId));
    }

    // A note ID of zero returns a bad request.
    @Test
    void invalidNoteIdReturnsBadRequest() {
        var error = assertThrows(ResponseStatusException.class,
                () -> recipeService.removeRecipeNote(ownerId, 0));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }
}
