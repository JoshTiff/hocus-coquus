package com.hocuscoquus.hocuscoquus.repository;

import com.hocuscoquus.hocuscoquus.entity.Ingredient;
import com.hocuscoquus.hocuscoquus.entity.Reaction;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.model.ReactionType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.hocuscoquus.hocuscoquus.entity.DietaryRestriction;
import java.util.List;
import java.util.Optional;

public interface RecipeRepository extends JpaRepository<Recipe, Long> {
    Recipe findById(long recipeId);
    Recipe findByRecipeId(long recipeId);
    Recipe getRecipeByRecipeId(long recipeId);

    List<Recipe> findByAccount_AccountIdOrderByRecipeNameAsc(long accountId);

    Optional<Recipe> findByRecipeIdAndAccount_AccountId(long recipeId, long accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Recipe> findForUpdateByRecipeIdAndAccount_AccountId(long recipeId, long accountId);

    @Query(value = """
            SELECT r
            FROM Recipe r
            LEFT JOIN r.reactions reaction ON reaction.reactionType = :positiveType
            GROUP BY r
            ORDER BY COUNT(reaction) DESC, r.recipeName ASC
            """,
            countQuery = "SELECT COUNT(r) FROM Recipe r")
    Page<Recipe> findAllByLikeCount(
            @Param("positiveType") ReactionType positiveType, Pageable pageable);

    @Query("SELECT reaction FROM Reaction reaction WHERE reaction.recipe.recipeId = :recipeId")
    List<Reaction> findByRecipe_RecipeId(@Param("recipeId") long recipeId);

    @Query("SELECT reaction FROM Reaction reaction WHERE reaction.account.accountId = :accountId")
    List<Reaction> findByAccount_AccountId(@Param("accountId") long accountId);

    @Query("SELECT reaction FROM Reaction reaction "
            + "WHERE reaction.recipe.recipeId = :recipeId AND reaction.account.accountId = :accountId")
    Reaction findByRecipe_RecipeIdAndAccount_AccountId(
            @Param("recipeId") long recipeId, @Param("accountId") long accountId);

    @Query(value = """
            SELECT DISTINCT r
            FROM Recipe r
            JOIN r.reactions reaction
            WHERE reaction.account.accountId = :accountId
              AND reaction.reactionType = :positiveType
            ORDER BY r.recipeName ASC
            """,
            countQuery = """
                    SELECT COUNT(DISTINCT r)
                    FROM Recipe r
                    JOIN r.reactions reaction
                    WHERE reaction.account.accountId = :accountId
                      AND reaction.reactionType = :positiveType
                    """)
    Page<Recipe> findLikedRecipesByAccount(
            @Param("accountId") long accountId,
            @Param("positiveType") ReactionType positiveType,
            Pageable pageable);

    @Query("""
    		SELECT r
	        FROM Recipe r
	        JOIN r.recipeIngredients ri
	        WHERE ri.ingredient IN :ingredients
	        GROUP BY r
	        ORDER BY COUNT(ri) DESC
    		""")
    List<Recipe> findByIngredients(@Param("ingredients") List<Ingredient> ingredients);

    @Query("""
            SELECT r
            FROM Recipe r
            WHERE NOT EXISTS (
                SELECT ri
                FROM RecipeIngredient ri
                JOIN ri.ingredient i
                JOIN i.dietaryRestriction dr
                WHERE ri.recipe = r
                  AND dr IN :dietaryRestrictions
            )
              AND r.account IS NOT NULL
            """)
    List<Recipe> findRecipesWithoutDietaryRestrictions(
            @Param("dietaryRestrictions") List<DietaryRestriction> dietaryRestrictions);

    @Query(value = """
            SELECT r
            FROM Recipe r
            LEFT JOIN r.reactions reaction ON reaction.reactionType = :positiveType
            WHERE r.account IS NOT NULL
              AND NOT EXISTS (
                  SELECT ri
                  FROM RecipeIngredient ri
                  JOIN ri.ingredient i
                  JOIN i.dietaryRestriction dr
                  WHERE ri.recipe = r
                    AND dr IN :dietaryRestrictions
              )
            GROUP BY r
            ORDER BY COUNT(reaction) DESC, r.recipeName ASC
            """,
            countQuery = """
                    SELECT COUNT(r)
                    FROM Recipe r
                    WHERE r.account IS NOT NULL
                      AND NOT EXISTS (
                          SELECT ri
                          FROM RecipeIngredient ri
                          JOIN ri.ingredient i
                          JOIN i.dietaryRestriction dr
                          WHERE ri.recipe = r
                            AND dr IN :dietaryRestrictions
                      )
                    """)
    Page<Recipe> findPageRecipesWithoutDietaryRestrictions(
            @Param("dietaryRestrictions") List<DietaryRestriction> dietaryRestrictions,
            @Param("positiveType") ReactionType positiveType,
            Pageable pageable);

    @NativeQuery("""
        WITH matches AS (
            SELECT
                RECIPE_ID,
                COUNT(*) AS MatchingIngredients,
                (COUNT(*)/(SELECT COUNT(*)FROM RECIPE_INGREDIENT WHERE RECIPE_ID=:similarToRecipeId)) AS MatchPercentage
            FROM
                RECIPE_INGREDIENT
            WHERE
                INGREDIENT_ID IN (SELECT INGREDIENT_ID FROM RECIPE_INGREDIENT WHERE RECIPE_ID=:similarToRecipeId)
                AND
                RECIPE_ID<>:similarToRecipeId
            GROUP BY
                RECIPE_ID
            ORDER BY
                MatchPercentage DESC
        )
        SELECT *
        FROM Recipe
        NATURAL JOIN matches""")
    List<Recipe> findBySimilarIngredients(@Param("similarToRecipeId") long similarToRecipeId);

    @Query("""
            SELECT r
            FROM Recipe r
            WHERE UPPER(r.recipeName) LIKE UPPER(CONCAT('%', :name, '%'))
              AND r.account IS NOT NULL
            """)
    List<Recipe> findByRecipeName(@Param("name") String name);
}
