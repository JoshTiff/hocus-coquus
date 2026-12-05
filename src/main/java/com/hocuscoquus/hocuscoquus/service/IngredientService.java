package com.hocuscoquus.hocuscoquus.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;

@Service
public class IngredientService {
    private final IngredientRepository ingredientRepository;

    public IngredientService(IngredientRepository ingredientRepository) {
        this.ingredientRepository = Objects.requireNonNull(ingredientRepository);
    }

    public Ingredient createIngredient(Ingredient ingredient) {
        if (ingredient == null || ingredient.getIngredientName() == null) {
            throw new IllegalArgumentException("Invalid Ingredient Name");
        }

        String name = ingredient.getIngredientName().trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Invalid Ingredient Name");
        }
        ingredient.setIngredientName(name);

        if (ingredientRepository.existsByIngredientName(name)) {
            String msg = "The Ingredient '" + name + "' already exists.";
            throw new IllegalArgumentException(msg);
        }

        return ingredientRepository.save(ingredient);
    }

    public List<Ingredient> getAllIngredients() {
        return ingredientRepository.findAll();
    }
    
    public Optional<Ingredient> findIngredientByName(String name) {
        return Optional.ofNullable(ingredientRepository.findByIngredientName(name.strip().toLowerCase(Locale.ROOT)));
    }

    public Ingredient getIngredientByName(String name) {
        return findIngredientByName(name)
                .orElseThrow(() -> new RuntimeException("Ingredient '" + name + "'not found"));
    }
}
