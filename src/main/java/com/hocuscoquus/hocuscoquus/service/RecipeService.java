package com.hocuscoquus.hocuscoquus.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

import com.hocuscoquus.hocuscoquus.entity.*;
import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.CalendarEntry;
import com.hocuscoquus.hocuscoquus.entity.Reaction;
import com.hocuscoquus.hocuscoquus.entity.RecipeNote;
import com.hocuscoquus.hocuscoquus.entity.RecipeTag;
import com.hocuscoquus.hocuscoquus.model.*;
import com.hocuscoquus.hocuscoquus.model.RecipeEditRequest.IngredientRow;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeIngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeTagRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.constraints.NotNull;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.entity.Reaction;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.entity.RecipeIngredient;
import com.hocuscoquus.hocuscoquus.entity.RecipeNote;
import com.hocuscoquus.hocuscoquus.entity.RecipeTag;
import com.hocuscoquus.hocuscoquus.model.IngredientModel;
import com.hocuscoquus.hocuscoquus.model.ReactionType;
import com.hocuscoquus.hocuscoquus.model.RecipeCreateRequest;
import com.hocuscoquus.hocuscoquus.model.RecipeEditRequest;
import com.hocuscoquus.hocuscoquus.model.RecipeEditRequest.IngredientRow;
import com.hocuscoquus.hocuscoquus.model.RecipeIngredientCreateRequest;
import com.hocuscoquus.hocuscoquus.model.RecipeIngredientRecord;
import com.hocuscoquus.hocuscoquus.model.RecipeNoteCreateRequest;
import com.hocuscoquus.hocuscoquus.model.RecipeNoteUpdateRequest;
import com.hocuscoquus.hocuscoquus.model.RecipeRecord;
import com.hocuscoquus.hocuscoquus.model.RecipeTagUpdateRequest;
import com.hocuscoquus.hocuscoquus.repository.IngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeIngredientRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeRepository;
import com.hocuscoquus.hocuscoquus.repository.RecipeTagRepository;

@Service
public class RecipeService {
	
	private final IngredientService ingredientService;
    private final RecipeRepository recipeRepository;
    private final IngredientRepository ingredientRepository;
    @Autowired
    RecipeTagRepository tagRepository;
    @Autowired
    AccountService accountService;
    @PersistenceContext
    private EntityManager entityManager;

    // TODO: review/add constructor(s)
    public RecipeService(IngredientService ingredientService, RecipeRepository recipeRepository, RecipeIngredientRepository recipeIngredientRepository, IngredientRepository ingredientRepository) {
    	this.ingredientService = Objects.requireNonNull(ingredientService);
    	this.recipeRepository = Objects.requireNonNull(recipeRepository);
    	this.ingredientRepository = Objects.requireNonNull(ingredientRepository);
    }

    
    @Transactional
    public Recipe createRecipe(Account account, RecipeCreateRequest request) {

    	List<RecipeIngredient> recipeIngredientList = new ArrayList<>();
    	
    	Recipe r = Recipe.builder()
    			.setRecipeName(request.recipeName())
    			.setRecipeDescription(request.recipeDescription())
    			.setInstructions(request.instructions())
    			.setImage(request.image())
    			.setRecipeIngredients(recipeIngredientList)
    			.setAccount(account)
    			.build();
    	 
    	for (RecipeIngredientCreateRequest i : request.ingredients()) {
    		
    		//check if ingredient exists
		String ingredientName = i.ingredient().trim().toLowerCase(Locale.ROOT);
		Ingredient ingredient = ingredientRepository.findByIngredientName(ingredientName);
    		
    		//if it doesn't, create it
    		if (ingredient == null) {
    			ingredient = new Ingredient();
				ingredient.setIngredientName(ingredientName);
    			ingredient = ingredientService.createIngredient(ingredient);
    		}
    		
    		//create a new RecipeIngredient
    		RecipeIngredient ri = new RecipeIngredient();
    		ri.setIngredient(ingredient);
    		ri.setMeasurement(i.measurement());
    		ri.setQuantity(i.quantity());
    		ri.setRecipe(r);
    		//add it to our Recipe's Ingredient List
    		r.getRecipeIngredients().add(ri);
    	}
    	
    	
    	return recipeRepository.save(r);
    }


    public List<Recipe> searchRecipes() {
        // TODO: add implementation for this method

        List<Recipe> recipes = new ArrayList<>();
        return recipes;
    }

    public List<Recipe> listOwnedRecipes(long accountId) {
        return recipeRepository.findByAccount_AccountIdOrderByRecipeNameAsc(accountId);
    }

    @Transactional(readOnly = true)
    public Page<Recipe> browseRecipes(Pageable pageable) {
        return recipeRepository.findAllByLikeCount(ReactionType.POSITIVE, pageable);
    }

    @Transactional(readOnly = true)
    public Page<Recipe> listLikedRecipes(long accountId, Pageable pageable) {
        return recipeRepository.findLikedRecipesByAccount(
                accountId, ReactionType.POSITIVE, pageable);
    }

    public Recipe getOwnedRecipe(long recipeId, long accountId) {
        return recipeRepository.findByRecipeIdAndAccount_AccountId(recipeId, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found"));
    }

    @Transactional(readOnly = true)
    public RecipeEditRequest loadRecipeForEdit(long recipeId, long accountId) {
        Recipe recipe = getOwnedRecipe(recipeId, accountId);
        List<IngredientRow> ingredients = recipe.getRecipeIngredients().stream()
                .map(row -> new IngredientRow(row.getIngredient().getIngredientName(),
                        row.getQuantity(), row.getMeasurement()))
                .toList();
        return new RecipeEditRequest(recipe.getRecipeName(), recipe.getRecipeDescription(),
                recipe.getInstructions(), recipe.getImage(), ingredients);
    }

    @Transactional
    public void updateRecipe(long recipeId, long accountId, RecipeEditRequest request) {
        Recipe recipe = recipeRepository.findForUpdateByRecipeIdAndAccount_AccountId(recipeId, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found"));
        recipe.setRecipeName(request.recipeName());
        recipe.setRecipeDescription(request.recipeDescription());
        recipe.setInstructions(request.instructions());
        if (request.image() != null) {
            recipe.setImage(request.image().isBlank() ? null : request.image().strip());
        }
        if (request.ingredients() != null) {
            replaceRecipeIngredients(recipe, request.ingredients());
        }
    }

    private void replaceRecipeIngredients(Recipe recipe, List<IngredientRow> inputs) {
        List<RecipeIngredient> rows = new ArrayList<>();
        for (IngredientRow input : inputs) {
            if (!Double.isFinite(input.quantity())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid ingredient quantity");
            }
            String name = input.ingredient().strip().toLowerCase(Locale.ROOT);
            Ingredient ingredient = ingredientRepository.findByIngredientName(name);
            if (ingredient == null) {
                Ingredient newIngredient = new Ingredient();
                newIngredient.setIngredientName(name);
                ingredient = ingredientService.createIngredient(newIngredient);
            }

            RecipeIngredient row = new RecipeIngredient();
            row.setRecipe(recipe);
            row.setIngredient(ingredient);
            row.setQuantity(input.quantity());
            row.setMeasurement(input.measurement());
            rows.add(row);
        }
        recipe.getRecipeIngredients().clear();
        recipe.getRecipeIngredients().addAll(rows);
    }

    @Transactional
    public void deleteRecipe(long recipeId, long accountId) {
        if (recipeId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid recipe ID");
        }

        Recipe recipe = recipeRepository
                .findForUpdateByRecipeIdAndAccount_AccountId(recipeId, accountId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Recipe not found"));

        // Remove associations with recipe tags.
        for (RecipeTag tag : recipe.getRecipeTags()) {
            tag.getRecipes().remove(recipe);
        }

        // Remove associations with calendar entries.
        for (CalendarEntry entry : recipe.getCalendarEntries()) {
            entry.getRecipes().remove(recipe);
        }

        recipe.getRecipeTags().clear();
        recipe.getCalendarEntries().clear();

        // Delete the recipe and its dependent entities.
        recipeRepository.delete(recipe);
    }

    /**
     * Used to retrieve a pseudorandom {@link Recipe} object from the repository.
     * @return A pseudorandom {@link Recipe} object.
     */
    public Recipe getRandomRecipe(Long accountID) {
        // Thank you to Pedro Leite on StackOverflow for this helpful solution to finding
        // a random entry using Spring Data JPA!
        Recipe recipe;
        long entries = recipeRepository.count();
        int index = (int) (Math.random() * entries);
        Page<Recipe> result = recipeRepository.findAll(PageRequest.of(index, 1));
        if (result.hasContent()) {
            recipe = result.getContent().getFirst();
            if (accountID == null) {
                recipe.setVisibleRecipeTags(List.of());
                recipe.setVisibleRecipeNotes(List.of());
            } else {
                filterRecipeTags(accountID, recipe);
            }
            return recipe;
        } else {
            throw new RuntimeException("Unable to retrieve random recipe.");
        }
    }

    public Recipe likeRecipe(long recipeId, long accountId) {
        // TODO: add implementation for this method
        return null;
    }

    public Recipe dislikeRecipe(long recipeId, long accountId) {
        // TODO: add implementation for this method
        return null;
    }

    /**
     * Used to compute the number of reactions in the {@code reactions} array of a specific type.
     * @param reactionType The type of reaction we want to count.
     * @return The number of reactions in {@code reactions} of the specified type.
     */
    public int computeNumReactions(long recipeId, ReactionType reactionType) {
        Recipe recipe = recipeRepository.findByRecipeId(recipeId);
        if (recipe == null) {
            throw new IllegalArgumentException("Recipe not found: " + recipeId);
        }
        return recipe.computeNumReactions().get(reactionType);
    }

    @Transactional
    public Map<ReactionType, Integer> addReactionToRecipe(long recipeId, ReactionType type) {
        Recipe recipe = findRecipe(recipeId);
        Account account = currentAccount();
        Reaction reaction = recipeRepository.findByRecipe_RecipeIdAndAccount_AccountId(
                recipeId, account.getAccountId());

        if (reaction == null) {
            reaction = new Reaction();
            reaction.setRecipe(recipe);
            reaction.setAccount(account);
            recipe.getReactions().add(reaction);
        }
        reaction.setReactionType(type);
        entityManager.persist(reaction);
        return recipe.computeNumReactions();
    }

    @Transactional
    public Map<ReactionType, Integer> removeReactionFromRecipe(long recipeId) {
        Recipe recipe = findRecipe(recipeId);
        long authenticatedAccountId = currentAccount().getAccountId();
        Reaction reaction = recipeRepository.findByRecipe_RecipeIdAndAccount_AccountId(
                recipeId, authenticatedAccountId);
        if (reaction != null) {
            recipe.getReactions().remove(reaction);
            entityManager.remove(reaction);
        }
        return recipe.computeNumReactions();
    }

    @Transactional
    public RecipeNote addRecipeNote(
            long accountId, RecipeNoteCreateRequest request) {

        if (request == null
                || request.recipeId() == null
                || request.recipeId() <= 0
                || request.message() == null
                || request.message().isBlank()
                || request.message().length() > 255) {
            throw new IllegalArgumentException("Invalid recipe note");
        }

        Recipe recipe = recipeRepository.findById(request.recipeId())
                .orElseThrow(() ->
                        new NoSuchElementException("Recipe not found"));

        Account account = entityManager.find(Account.class, accountId);

        if (account == null) {
            throw new NoSuchElementException("Account not found");
        }

        RecipeNote note = new RecipeNote();
        note.setRecipe(recipe);
        note.setAccount(account);
        note.setMessage(request.message().trim());

        entityManager.persist(note);

        return note;
    }

    @Transactional
    public RecipeNote updateRecipeNote(long accountId, RecipeNoteUpdateRequest request) {
        if (request == null
                || request.recipeNoteId() == null
                || request.recipeNoteId() <= 0
                || request.message() == null
                || request.message().isBlank()
                || request.message().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid recipe note");
        }

        RecipeNote note = entityManager.find(RecipeNote.class, request.recipeNoteId());

        // Avoid revealing notes owned by other accounts
        if (note == null
                || note.getAccount() == null
                || note.getAccount().getAccountId() != accountId) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe note not found");
        }

        note.setMessage(request.message().trim());

        return note;
    }

    @Transactional
    public void removeRecipeNote(long accountId, long recipeNoteId) {
        if (recipeNoteId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid recipe note");
        }

        int deleted = entityManager.createQuery("""
                DELETE FROM RecipeNote note
                WHERE note.recipeNoteId = :recipeNoteId AND note.account.accountId = :accountId
                """)
                .setParameter("recipeNoteId", recipeNoteId)
                .setParameter("accountId", accountId)
                .executeUpdate();

        if (deleted == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe note not found");
        }
    }

    private Recipe findRecipe(long recipeId) {
        Recipe recipe = recipeRepository.findByRecipeId(recipeId);
        if (recipe == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found: " + recipeId);
        }
        return recipe;
    }

    private Account currentAccount() {
        return ((AccountDetails) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).getAccount();
    }

    public List<Recipe> searchRecipesByIngredients(List<IngredientModel> ingredients) {
        // TODO: add implementation for this method

        //return recipeRepository.findByIngredients(List.copyOf(ingredients));
    	return null;
    }

    public void downloadRecipe() {
        // TODO: add implementation for this method
    }

    public void printRecipe() {
        // TODO: add implementation for this method
    }

    public void shareRecipeBySMS() {
        // TODO: add implementation for this method
    }

    /**
     * Tags a given recipe with a recipe tag for a given account.
     * @param accountID {@link Account} tagging the recipe.
     * @param recipeID ID of the {@link Recipe} object being tagged.
     * @param tagName String tag name.
     * @return {@link RecipeTag} object representation of the added tag.
     */
    @Transactional
    public RecipeTag addRecipeTag(long accountID, long recipeID, String tagName) {
        if (tagName != null && !tagName.isBlank()) {
            // Get tag by account and tag name and add it as a new tag if it is not present.
            Recipe recipe = getRecipeByID(recipeID);
            Account account = accountService.getAccountByID(accountID);
            RecipeTag recipeTag = tagRepository.findByAccountAndTag(account, tagName);
            if (recipeTag == null) {
                recipeTag = new RecipeTag();
                recipeTag.setTag(tagName);
                recipeTag.setAccount(accountService.getAccountByID(accountID));
                recipeTag.getRecipes().add(recipe);
            }
            // Ensure recipe not already associated with tag.
            if (!recipeTag.getRecipes().contains(recipe)) {
                recipeTag.getRecipes().add(recipe);
            }
            tagRepository.save(recipeTag);
            return recipeTag;
        } else {
            throw new IllegalArgumentException("Tag name cannot be empty!");
        }
    }

    /**
     * Removes an entire recipe tag from a given account.
     * @param accountID {@link Account} tagging the recipe.
     * @param recipeTagID ID of the {@link RecipeTag} object to remove from the account.
     * @return {@link RecipeTag} object representation of the removed tag.
     */
    @Transactional
    public RecipeTag removeRecipeTag(long accountID, long recipeTagID) {
        RecipeTag recipeTag = tagRepository.findByRecipeTagId(recipeTagID);
        if (recipeTag != null) {
            // Get related recipes while we are inside a @Transactional class.
            // If there are no related recipes, return an empty array list.
            if (recipeTag.getRecipes().isEmpty())
                recipeTag.setRecipes(new ArrayList<>(0));
            if (recipeTag.getAccount().getAccountId() == accountID) {
                tagRepository.deleteByRecipeTagId(recipeTagID);
                return recipeTag;
            } else {
                throw new IllegalArgumentException("Cannot delete another user's recipe tag.");
            }
        } else {
            throw new IllegalArgumentException("Recipe tag ID not found.");
        }
    }

    /**
     * Removes a recipe tag from a given recipe for a given account.
     * @param accountID {@link Account} from which to remove the recipe tag for the given recipe.
     * @param recipeTagID ID of the {@link RecipeTag} object to remove from the recipe.
     * @param recipeID ID of the {@link Recipe} from which to remove the tag.
     * @return {@link RecipeTag} object representation of the removed tag.
     */
    @Transactional
    public RecipeTag removeRecipeTagFromRecipe(long accountID, long recipeTagID, long recipeID) {
        RecipeTag recipeTag = tagRepository.findByRecipeTagId(recipeTagID);
        Recipe recipe = getRecipeByID(recipeID);
        if (recipe != null) {
            if (recipeTag != null) {
                // Get related recipes while we are inside a @Transactional class.
                if (recipeTag.getAccount().getAccountId() == accountID) {
                    // Remove tag from recipe.
                    recipe.getRecipeTags().remove(recipeTag);
                    // Remove recipe from tag.
                    recipeTag.getRecipes().remove(recipe);
                    // Save both tag and recipe to update.
                    tagRepository.save(recipeTag);
                    recipeRepository.save(recipe);
                    return recipeTag;
                } else {
                    throw new IllegalArgumentException("Cannot delete another user's recipe tag.");
                }
            } else {
                throw new IllegalArgumentException("Recipe tag ID not found.");
            }
        } else {
            throw new IllegalArgumentException("Recipe ID not found.");
        }
    }

    /**
     * Used to retrieve all recipe tags associated with a given account ID.
     * @param accountID ID of the {@link Account} object from which to query recipe tags.
     * @return A list of {@link RecipeTag} objects representing the account's recipe tags.
     */
    public List<RecipeTag> getRecipeTagsByAccount(long accountID) {
        Account account = accountService.getAccountByID(accountID);
        if (account == null)
            throw new IllegalArgumentException("No account found for given ID.");
        return tagRepository.findByAccount(account);
    }

    /**
     * Used to retrieve a specific recipe tag from an account.
     * @param accountId ID of the {@link Account} object from which to query the recipe tag.
     * @param recipeTagId ID of the {@link RecipeTag} object we want to query.
     * @return A {@link RecipeTag} object representation of the account's recipe tag.
     */
    public RecipeTag getRecipeTag(long accountId, long recipeTagId) {
        RecipeTag recipeTag = tagRepository.findByRecipeTagId(recipeTagId);
        if (recipeTag == null)
            throw new IllegalArgumentException("Recipe tag ID not found.");
        if (recipeTag.getAccount().getAccountId() != accountId)
            throw new IllegalArgumentException("Recipe tag ID not associated with account.");
        return recipeTag;
    }

    /**
     * Used to rename a specific recipe tag from an account.
     * 
     * @param accountId ID of the {@link Account} that owns the recipe tag.
     * @param recipeTagId ID of the {@link RecipeTag} object to update.
     * @param request {@link RecipeTagUpdateRequest} holding the new tag name.
     * @return {@link RecipeTag} object representation of the updated tag.
     */
    @Transactional
    public RecipeTag updateRecipeTag(long accountId, long recipeTagId, RecipeTagUpdateRequest request) {
        RecipeTag recipeTag = tagRepository.findByRecipeTagId(recipeTagId);

        if (recipeTag == null) {
            throw new IllegalArgumentException("Recipe tag ID not found.");
        }

        if (recipeTag.getAccount().getAccountId() != accountId) {
            throw new IllegalArgumentException("Recipe tag ID not associated with account.");
        }

        RecipeTag existingTag = tagRepository.findByAccountAndTag(recipeTag.getAccount(), request.tag());
        if (existingTag != null && existingTag.getRecipeTagId() != recipeTagId) {
            throw new IllegalArgumentException("Recipe tag name already exists.");
        }

        recipeTag.setTag(request.tag());
        tagRepository.save(recipeTag);
        return recipeTag;
    }

    @Transactional(readOnly = true)
    public Recipe getRecipeByID(long recipeID) {
        return getRecipeByID(recipeID, null);
    }

    @Transactional(readOnly = true)
    public Recipe getRecipeByID(long recipeID, Long accountId) {
        Recipe recipe = recipeRepository.findByRecipeId(recipeID);
        if (recipe == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found");
        }
        if (accountId == null) {
            recipe.setVisibleRecipeTags(List.of());
            recipe.setVisibleRecipeNotes(List.of());
        } else {
            filterRecipeTags(accountId, recipe);
        }
        recipe.getRecipeIngredients().forEach(recipeIngredient -> {
            if (recipeIngredient.getIngredient() != null) {
                recipeIngredient.getIngredient().getIngredientName();
            }
        });
        recipe.getRecipeTags().forEach(recipeTag -> recipeTag.getTag());
        recipe.getRecipeNotes().forEach(recipeNote -> recipeNote.getMessage());
        return recipe;
    }

    @Transactional(readOnly = true)
    public List<Recipe> getSimilarRecipes(long recipeID, Long accountID) {
        Recipe originalRecipe = recipeRepository.getRecipeByRecipeId(recipeID);
        if (originalRecipe != null) {
            List<Recipe> recipes = recipeRepository.findBySimilarIngredients(recipeID);
            if (accountID != null) {
                for (Recipe recipe : recipes)
                    filterRecipeTags(accountID, recipe);
            }
            return recipes;
        } else
            throw new IllegalArgumentException("Recipe ID not found.");
    }

    /**
     * Retrieves a recipe and scales its ingredient quantities by a scalar
     * without modifying the original recipe in the database.
     * @param recipeId ID of the recipe to scale.
     * @param accountId ID of the requesting account, or null if unauthenticated.
     * @param scalar Multiplier applied to each ingredient quantity.
     * @return {@link RecipeRecord} representing the recipe with scaled ingredients.
     * @throws ResponseStatusException If the scalar is invalid, a scaled
     *         quantity is not finite, or the recipe does not exist.
     */
    @Transactional(readOnly = true)
    public RecipeRecord scaleIngredients(long recipeId, Long accountId, double scalar) {
        if (!Double.isFinite(scalar) || scalar <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Scalar must be a finite positive number");
        }

        Recipe recipe = getRecipeByID(recipeId, accountId);

        RecipeRecord scaledRecipe = RecipeRecord.getRecord(recipe, scalar);

        for (RecipeIngredientRecord ingredient : scaledRecipe.ingredients()) {
            if (!Double.isFinite(ingredient.quantity())) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Scaled ingredient quantity exceeds supported range");
            }
        }

        return scaledRecipe;
    }

    /**
     * Filters recipe tags for an individual account.
     * @param accountId ID of the account.
     * @param recipe Recipe with tags to filter.
     */
    private static void filterRecipeTags(@NotNull long accountId, Recipe recipe) {
        recipe.setVisibleRecipeTags(recipe.getRecipeTags().stream()
                .filter(tag -> tag.getAccount() != null
                        && tag.getAccount().getAccountId() == accountId)
                .toList());
        recipe.setVisibleRecipeNotes(recipe.getRecipeNotes().stream()
                .filter(note -> note.getAccount() != null
                        && note.getAccount().getAccountId() == accountId)
                .toList());
    }
}
