package com.hocuscoquus.hocuscoquus.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.handler.RecipeHandler;
import com.hocuscoquus.hocuscoquus.model.RecipeTagUpdateRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/recipe-tags")
public class RecipeTagController {
    private final RecipeHandler recipeHandler;

    public RecipeTagController(RecipeHandler recipeHandler) {
        this.recipeHandler = recipeHandler;
    }

    @PutMapping("/add-tag/{recipeID}")
    public ResponseEntity<?> addRecipeTag(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long recipeID,
            @RequestParam String tagName) {
        if (details == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }
        return recipeHandler.addRecipeTag(details.getAccountId(), recipeID, tagName);
    }

    @DeleteMapping("/delete-tag/{recipeTagId}")
    public ResponseEntity<?> deleteRecipeTag(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long recipeTagId,
            @RequestParam(required = false) Long recipeId) {
        if (details == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }
        if (recipeId == null) // Delete entire recipe tag.
            return recipeHandler.deleteRecipeTag(details.getAccountId(), recipeTagId);
        else // Delete recipe tag from single recipe.
            return recipeHandler.deleteRecipeTagFromRecipe(details.getAccountId(), recipeTagId, recipeId);
    }

    @GetMapping("/view-all")
    public ResponseEntity<?> getRecipeTagsByAccount(@AuthenticationPrincipal AccountDetails details) {
        if (details == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }
        return recipeHandler.getRecipeTagsByAccount(details.getAccountId());
    }

    @GetMapping("/view-tag/{recipeTagId}")
    public ResponseEntity<?> getRecipeTagsByAccount(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long recipeTagId) {
        if (details == null) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.UNAUTHORIZED).build();
        }
        return recipeHandler.getRecipeTag(details.getAccountId(), recipeTagId);
    }

    @PutMapping("/update-tag/{recipeTagId}")
    public ResponseEntity<?> updateRecipeTag(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long recipeTagId,
            @Valid @RequestBody RecipeTagUpdateRequest request) {
        if (details == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return recipeHandler.updateRecipeTag(details.getAccountId(), recipeTagId, request);
    }
}
