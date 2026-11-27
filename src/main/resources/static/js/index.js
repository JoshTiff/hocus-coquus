            const pantryForm = document.getElementById('pantry-form');
            const pantryInput = document.getElementById('pantry-ingredient-input');
            const pantryList = document.getElementById('pantry-list');
            const pantryStatus = document.getElementById('pantry-status');
            const ingredientSuggestions = document.getElementById('pantry-ingredient-suggestions');
            const isAuthenticated = pantryForm.dataset.authenticated === 'true';
            const pantryAddButton = pantryForm.querySelector('button[type="submit"]');

            const showPantryStatus = (message, isError) => {
                pantryStatus.textContent = message;
                pantryStatus.classList.toggle('is-error', isError);
            };

            const getPantryIngredientIds = () => Array.from(
                pantryList.querySelectorAll('li[data-ingredient-id]')
            ).map((item) => Number(item.dataset.ingredientId));

            const setPantryBusy = (busy) => {
                pantryInput.disabled = busy || !isAuthenticated;
                if (pantryAddButton) {
                    pantryAddButton.disabled = busy;
                }
                pantryList.querySelectorAll('.pantry-remove').forEach((button) => {
                    button.disabled = busy;
                });
            };

            const updatePantry = async (ingredientIds) => {
                const response = await fetch(pantryForm.dataset.updateUrl, {
                    method: 'PATCH',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({
                        currentPassword: null,
                        newPassword: null,
                        ingredientIds,
                        dietaryRestrictionNames: null
                    })
                });
                if (!response.ok) {
                    throw new Error('Could not update your pantry.');
                }
            };

            const addIngredientSuggestion = (ingredient) => {
                const exists = Array.from(ingredientSuggestions.options).some(
                    (option) => Number(option.dataset.ingredientId) === Number(ingredient.id)
                );
                if (exists) {
                    return;
                }
                const option = document.createElement('option');
                option.value = ingredient.name;
                option.dataset.ingredientId = ingredient.id;
                ingredientSuggestions.append(option);
            };

            const createPantryItem = (ingredient) => {
                const item = document.createElement('li');
                item.dataset.ingredientId = ingredient.id;
                const name = document.createElement('span');
                name.textContent = ingredient.name;
                const removeButton = document.createElement('button');
                removeButton.className = 'icon pantry-remove';
                removeButton.type = 'button';
                removeButton.setAttribute(
                    'aria-label',
                    `Remove ${ingredient.name} from pantry`
                );
                const icon = document.createElement('span');
                icon.className = 'material-symbols-outlined';
                icon.setAttribute('aria-hidden', 'true');
                icon.textContent = 'delete';
                removeButton.append(icon);
                item.append(name, removeButton);
                return item;
            };

            if (isAuthenticated) {
                pantryForm.addEventListener('submit', async (event) => {
                    event.preventDefault();
                    const name = pantryInput.value.trim();
                    if (!name) {
                        showPantryStatus('Enter an ingredient name.', true);
                        pantryInput.focus();
                        return;
                    }

                    setPantryBusy(true);
                    showPantryStatus('', false);
                    let wasCreated = false;
                    try {
                        const suggestion = Array.from(ingredientSuggestions.options).find(
                            (option) => option.value.trim().toLowerCase() === name.toLowerCase()
                        );
                        let ingredient;
                        if (suggestion) {
                            ingredient = {
                                id: Number(suggestion.dataset.ingredientId),
                                name: suggestion.value
                            };
                        } else {
                            const createResponse = await fetch(pantryForm.dataset.createUrl, {
                                method: 'POST',
                                headers: { 'Content-Type': 'application/json' },
                                body: JSON.stringify({ name })
                            });
                            if (!createResponse.ok) {
                                const message = (await createResponse.text()).trim();
                                throw new Error(message || 'Could not create that ingredient.');
                            }
                            ingredient = await createResponse.json();
                            wasCreated = true;
                        }

                        if (!ingredient.id || !ingredient.name) {
                            throw new Error('The ingredient service returned invalid data.');
                        }
                        if (wasCreated) {
                            addIngredientSuggestion(ingredient);
                        }
                        if (getPantryIngredientIds().includes(Number(ingredient.id))) {
                            showPantryStatus('That ingredient is already in your pantry.', true);
                            return;
                        }

                        await updatePantry([...getPantryIngredientIds(), Number(ingredient.id)]);
                        pantryList.querySelector('.pantry-empty')?.remove();
                        pantryList.append(createPantryItem(ingredient));
                        addIngredientSuggestion(ingredient);
                        pantryForm.reset();
                        showPantryStatus('Ingredient added to your pantry.', false);
                    } catch (error) {
                        showPantryStatus(
                            wasCreated
                                ? 'Ingredient created, but it could not be added to your pantry. Try adding it again.'
                                : (error.message || 'Could not add that ingredient to your pantry.'),
                            true
                        );
                    } finally {
                        setPantryBusy(false);
                    }
                });

                pantryList.addEventListener('click', async (event) => {
                    const removeButton = event.target.closest('.pantry-remove');
                    if (!removeButton) {
                        return;
                    }

                    const item = removeButton.closest('li[data-ingredient-id]');
                    const ingredientId = Number(item.dataset.ingredientId);
                    const remainingIds = getPantryIngredientIds()
                        .filter((id) => id !== ingredientId);
                    setPantryBusy(true);
                    showPantryStatus('', false);
                    try {
                        await updatePantry(remainingIds);
                        item.remove();
                        if (getPantryIngredientIds().length === 0) {
                            const emptyMessage = document.createElement('li');
                            emptyMessage.className = 'pantry-empty';
                            emptyMessage.textContent = 'Your pantry is empty.';
                            pantryList.append(emptyMessage);
                        }
                        showPantryStatus('Ingredient removed from your pantry.', false);
                    } catch (error) {
                        showPantryStatus(
                            error.message || 'Could not remove that ingredient from your pantry.',
                            true
                        );
                    } finally {
                        setPantryBusy(false);
                    }
                });
            }
