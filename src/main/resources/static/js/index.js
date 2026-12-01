            const guestPantryStorageKey = 'hocus-coquus.guest-pantry';
            const pantryForm = document.getElementById('pantry-form');
            const pantryInput = document.getElementById('pantry-ingredient-input');
            const pantryList = document.getElementById('pantry-list');
            const pantryStatus = document.getElementById('pantry-status');
            const ingredientSuggestions = document.getElementById('pantry-ingredient-suggestions');
            const isAuthenticated = pantryForm.dataset.authenticated === 'true';
            const pantryAddButton = pantryForm.querySelector('button[type="submit"]');
            let guestIngredientSequence = 0;

            const showPantryStatus = (message, isError) => {
                pantryStatus.textContent = message;
                pantryStatus.classList.toggle('is-error', isError);
            };

            const getPantryIngredientIds = () => Array.from(
                pantryList.querySelectorAll('li[data-ingredient-id]')
            ).map((item) => Number(item.dataset.ingredientId));

            const setPantryBusy = (busy) => {
                pantryInput.disabled = busy;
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

            const getGuestPantry = () => Array.from(
                pantryList.querySelectorAll('li[data-ingredient-id]')
            ).map((item) => ({
                id: item.dataset.ingredientId,
                name: item.querySelector('span').textContent.trim()
            }));

            const restoreGuestPantry = () => {
                const storedPantry = sessionStorage.getItem(guestPantryStorageKey);
                if (!storedPantry) {
                    return;
                }

                let ingredients;
                try {
                    ingredients = JSON.parse(storedPantry);
                } catch (error) {
                    console.error('Could not read the temporary pantry.', error);
                    sessionStorage.removeItem(guestPantryStorageKey);
                    showPantryStatus('Your temporary pantry could not be restored and was cleared.', true);
                    return;
                }
                if (!Array.isArray(ingredients) || ingredients.some((ingredient) =>
                    !ingredient || !ingredient.id || typeof ingredient.name !== 'string'
                        || !ingredient.name.trim())) {
                    sessionStorage.removeItem(guestPantryStorageKey);
                    showPantryStatus('Your temporary pantry data was invalid and has been cleared.', true);
                    return;
                }

                pantryList.querySelector('.pantry-empty')?.remove();
                ingredients.forEach((ingredient) => pantryList.append(createPantryItem(ingredient)));
            };

            if (isAuthenticated) {
                sessionStorage.removeItem(guestPantryStorageKey);
            } else {
                restoreGuestPantry();
            }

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
                    } else if (isAuthenticated) {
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
                    } else {
                        ingredient = {
                            id: `guest-${Date.now()}-${++guestIngredientSequence}`,
                            name
                        };
                    }

                    if (!ingredient.id || !ingredient.name) {
                        throw new Error('The ingredient service returned invalid data.');
                    }
                    if (wasCreated) {
                        addIngredientSuggestion(ingredient);
                    }
                    const alreadyInPantry = Array.from(
                        pantryList.querySelectorAll('li[data-ingredient-id]')
                    ).some((item) => item.querySelector('span').textContent.trim().toLowerCase()
                        === ingredient.name.trim().toLowerCase());
                    if (alreadyInPantry) {
                        showPantryStatus('That ingredient is already in your pantry.', true);
                        return;
                    }

                    if (isAuthenticated) {
                        await updatePantry([...getPantryIngredientIds(), Number(ingredient.id)]);
                    } else {
                        sessionStorage.setItem(guestPantryStorageKey, JSON.stringify([
                            ...getGuestPantry(),
                            ingredient
                        ]));
                    }
                    pantryList.querySelector('.pantry-empty')?.remove();
                    pantryList.append(createPantryItem(ingredient));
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
                    if (isAuthenticated) {
                        await updatePantry(remainingIds);
                    } else {
                        sessionStorage.setItem(guestPantryStorageKey, JSON.stringify(
                            getGuestPantry().filter((ingredient) =>
                                ingredient.id !== item.dataset.ingredientId)
                        ));
                    }
                    item.remove();
                    if (getPantryIngredientIds().length === 0) {
                        const emptyMessage = document.createElement('li');
                        emptyMessage.className = 'pantry-empty';
                        emptyMessage.textContent = isAuthenticated
                            ? 'Your pantry is empty.'
                            : 'Your temporary pantry is empty.';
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
