const createRecipeForm = document.getElementById('createRecipeForm');
const recipeIngredientRows = document.getElementById('recipeIngredientRows');
const createRecipeError = document.getElementById('createRecipeError');
const addRecipeIngredientButton = document.getElementById('addRecipeIngredient');

const createIngredientRow = () => {
    const row = document.createElement('div');
    row.className = 'create-recipe-ingredient-row';

    const ingredient = document.createElement('input');
    ingredient.type = 'text';
    ingredient.name = 'ingredient';
    ingredient.placeholder = 'Ingredient';
    ingredient.setAttribute('aria-label', 'Ingredient');
    ingredient.maxLength = 255;

    const quantity = document.createElement('input');
    quantity.type = 'number';
    quantity.name = 'quantity';
    quantity.placeholder = 'Quantity';
    quantity.setAttribute('aria-label', 'Quantity');
    quantity.min = '0.000001';
    quantity.step = 'any';

    const measurement = document.createElement('input');
    measurement.type = 'text';
    measurement.name = 'measurement';
    measurement.placeholder = 'Unit (optional)';
    measurement.setAttribute('aria-label', 'Unit');
    measurement.maxLength = 255;

    const removeButton = document.createElement('button');
    removeButton.className = 'btn-outline';
    removeButton.type = 'button';
    removeButton.textContent = 'Remove';
    removeButton.addEventListener('click', () => row.remove());

    row.append(ingredient, quantity, measurement, removeButton);
    recipeIngredientRows.append(row);
};

addRecipeIngredientButton.addEventListener('click', createIngredientRow);

createRecipeForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    createRecipeError.hidden = true;

    const ingredients = [];
    for (const row of recipeIngredientRows.querySelectorAll('.create-recipe-ingredient-row')) {
        const ingredient = row.querySelector('[name="ingredient"]').value.trim();
        const quantityValue = row.querySelector('[name="quantity"]').value.trim();
        const measurement = row.querySelector('[name="measurement"]').value.trim();
        if (!ingredient && !quantityValue && !measurement) {
            continue;
        }
        const quantity = Number(quantityValue);
        if (!ingredient || !quantityValue || !Number.isFinite(quantity) || quantity <= 0) {
            createRecipeError.textContent = 'Enter an ingredient and a positive quantity, or remove the empty row.';
            createRecipeError.hidden = false;
            return;
        }
        ingredients.push({ ingredient, quantity, measurement: measurement || null });
    }

    const submitButton = createRecipeForm.querySelector('[type="submit"]');
    submitButton.disabled = true;
    addRecipeIngredientButton.disabled = true;

    try {
        const response = await fetch(createRecipeForm.dataset.createUrl, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                recipeName: createRecipeForm.elements.recipeName.value.trim(),
                recipeDescription: createRecipeForm.elements.recipeDescription.value.trim() || null,
                instructions: createRecipeForm.elements.instructions.value.trim() || null,
                image: createRecipeForm.elements.image.value.trim() || null,
                ingredients
            })
        });
        if (!response.ok) {
            throw new Error('Recipe creation failed');
        }

        const recipe = await response.json();
        if (!recipe || !recipe.id) {
            throw new Error('Recipe creation returned no recipe ID');
        }
        window.location.assign(createRecipeForm.dataset.viewUrlPrefix + recipe.id);
    } catch (error) {
        createRecipeError.textContent = 'Unable to create the recipe. Check your entries and try again.';
        createRecipeError.hidden = false;
        submitButton.disabled = false;
        addRecipeIngredientButton.disabled = false;
    }
});
