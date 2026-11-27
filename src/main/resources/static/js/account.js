            const accountInfoForm = document.getElementById('account-info-form');
            const accountInfoStatus = document.getElementById('account-info-status');
            const accountInfoSubmitButton = accountInfoForm.querySelector('button[type="submit"]');

            const showAccountInfoStatus = (message, isError) => {
                accountInfoStatus.textContent = message;
                accountInfoStatus.classList.toggle('is-error', isError);
            };

            accountInfoForm.addEventListener('submit', async (event) => {
                event.preventDefault();
                accountInfoSubmitButton.disabled = true;
                showAccountInfoStatus('', false);

                const formData = new FormData(accountInfoForm);
                const newPassword = formData.get('newPassword');
                try {
                    const response = await fetch(accountInfoForm.dataset.updateUrl, {
                        method: 'PATCH',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify({
                            firstName: formData.get('firstName'),
                            email: formData.get('email'),
                            currentPassword: newPassword ? formData.get('currentPassword') : null,
                            newPassword: newPassword || null
                        })
                    });
                    if (!response.ok) {
                        const body = await response.text();
                        let message = body.trim();
                        if (response.headers.get('content-type')?.includes('json')) {
                            try {
                                const problem = JSON.parse(body);
                                message = problem.detail || problem.message || message;
                            } catch {
                                message = '';
                            }
                        }
                        throw new Error(message || 'Could not save your account information.');
                    }

                    document.getElementById('current-password').value = '';
                    document.getElementById('new-password').value = '';
                    showAccountInfoStatus('Account information updated.', false);
                } catch (error) {
                    showAccountInfoStatus(
                        error.message || 'Could not save your account information.',
                        true
                    );
                } finally {
                    accountInfoSubmitButton.disabled = false;
                }
            });

            const restrictionForm = document.getElementById('dietary-restriction-form');
            const restrictionList = document.getElementById('dietary-restriction-list');
            const restrictionEmpty = document.getElementById('dietary-restriction-empty');
            const restrictionStatus = document.getElementById('dietary-restriction-status');
            const ingredientPicker = document.getElementById('dietary-restriction-ingredients');
            const ingredientFilter = document.getElementById('dietary-restriction-ingredient-filter');
            const restrictionEndpoint = restrictionList.dataset.deleteUrl;

            const showRestrictionStatus = (message, isError) => {
                restrictionStatus.textContent = message;
                restrictionStatus.classList.toggle('is-error', isError);
            };

            const createRestrictionDetails = (restrictionName, ingredientNames) => {
                const details = document.createElement('div');
                details.className = 'dietary-restriction-details';
                const name = document.createElement('strong');
                name.className = 'dietary-restriction-name';
                name.textContent = restrictionName;
                const ingredientHeading = document.createElement('span');
                ingredientHeading.className = 'dietary-restriction-ingredient-heading';
                ingredientHeading.textContent = 'Ingredients to exclude:';
                if (ingredientNames.length === 0) {
                    const emptyIngredients = document.createElement('span');
                    emptyIngredients.className = 'dietary-restriction-no-ingredients';
                    emptyIngredients.textContent = 'None selected';
                    details.append(name, ingredientHeading, emptyIngredients);
                } else {
                    const ingredientList = document.createElement('ul');
                    ingredientList.className = 'dietary-restriction-saved-ingredients';
                    ingredientNames.forEach((ingredientName) => {
                        const ingredient = document.createElement('li');
                        ingredient.textContent = ingredientName;
                        ingredientList.append(ingredient);
                    });
                    details.append(name, ingredientHeading, ingredientList);
                }
                return details;
            };

            const createIngredientIdMarker = (ingredientId) => {
                const marker = document.createElement('span');
                marker.className = 'dietary-restriction-ingredient-id';
                marker.dataset.ingredientId = ingredientId;
                marker.hidden = true;
                return marker;
            };

            const createActionButton = (className, text, label) => {
                const button = document.createElement('button');
                button.className = className;
                button.type = 'button';
                button.textContent = text;
                button.setAttribute('aria-label', label);
                return button;
            };

            const createRestrictionItem = (restriction) => {
                const item = document.createElement('li');
                item.className = 'dietary-restriction-item';
                item.dataset.restrictionId = restriction.dietaryRestrictionId;
                const content = document.createElement('div');
                content.className = 'dietary-restriction-content';
                content.append(createRestrictionDetails(
                    restriction.dietaryRestrictionName,
                    restriction.ingredientNames || []
                ));
                (restriction.ingredientIds || []).forEach((ingredientId) => {
                    content.append(createIngredientIdMarker(ingredientId));
                });
                const actions = document.createElement('div');
                actions.className = 'dietary-restriction-actions';
                actions.append(
                    createActionButton(
                        'dietary-restriction-edit',
                        'Edit',
                        `Edit ${restriction.dietaryRestrictionName}`
                    ),
                    createActionButton(
                        'dietary-restriction-remove',
                        'Remove',
                        `Remove ${restriction.dietaryRestrictionName}`
                    )
                );
                item.append(content, actions);
                return item;
            };

            const addIngredientsToCatalog = (restriction) => {
                const knownIds = new Set(
                    Array.from(ingredientPicker.querySelectorAll('input[type="checkbox"]'))
                        .map((checkbox) => Number(checkbox.value))
                );
                (restriction.ingredientIds || []).forEach((ingredientId, index) => {
                    if (knownIds.has(Number(ingredientId))) {
                        return;
                    }
                    const option = document.createElement('label');
                    option.className = 'dietary-restriction-ingredient';
                    const checkbox = document.createElement('input');
                    checkbox.type = 'checkbox';
                    checkbox.value = ingredientId;
                    const name = document.createElement('span');
                    name.textContent = (restriction.ingredientNames || [])[index] || '';
                    option.append(checkbox, name);
                    ingredientPicker.append(option);
                    knownIds.add(Number(ingredientId));
                });
                Array.from(ingredientPicker.querySelectorAll('.dietary-restriction-ingredient'))
                    .sort((left, right) => left.textContent.localeCompare(right.textContent))
                    .forEach((option) => ingredientPicker.append(option));
            };

            const updateIngredientVisibility = (filter, picker) => {
                const query = filter.value.trim().toLowerCase();
                picker.querySelectorAll('.dietary-restriction-ingredient')
                    .forEach((option) => {
                        option.hidden = !option.textContent.toLowerCase().includes(query);
                    });
            };

            const createNewIngredientEntry = (idPrefix) => {
                const names = [];
                const entry = document.createElement('div');
                entry.className = 'dietary-restriction-new-ingredient';
                const label = document.createElement('label');
                const inputId = `${idPrefix}-name`;
                label.htmlFor = inputId;
                label.textContent = 'Add an ingredient not listed';
                const controls = document.createElement('div');
                controls.className = 'dietary-restriction-new-ingredient-controls';
                const input = document.createElement('input');
                input.id = inputId;
                input.type = 'text';
                input.maxLength = 255;
                input.placeholder = 'e.g. peanuts';
                const addButton = document.createElement('button');
                addButton.className = 'btn';
                addButton.type = 'button';
                addButton.textContent = 'Add ingredient';
                const list = document.createElement('ul');
                list.className = 'dietary-restriction-pending-ingredients';
                controls.append(input, addButton);
                entry.append(label, controls, list);

                const renderNames = () => {
                    list.replaceChildren();
                    names.forEach((name, index) => {
                        const item = document.createElement('li');
                        const value = document.createElement('span');
                        value.textContent = name;
                        const removeButton = document.createElement('button');
                        removeButton.type = 'button';
                        removeButton.textContent = 'Remove';
                        removeButton.setAttribute('aria-label', `Remove ${name}`);
                        removeButton.addEventListener('click', () => {
                            names.splice(index, 1);
                            renderNames();
                        });
                        item.append(value, removeButton);
                        list.append(item);
                    });
                };
                const addName = () => {
                    const name = input.value.trim();
                    if (!name) {
                        showRestrictionStatus('Enter an ingredient name.', true);
                        input.focus();
                        return;
                    }
                    if (names.some((existing) => existing.toLowerCase() === name.toLowerCase())) {
                        showRestrictionStatus('That ingredient is already in the list.', true);
                        input.focus();
                        return;
                    }
                    names.push(name);
                    input.value = '';
                    renderNames();
                    showRestrictionStatus('', false);
                };
                addButton.addEventListener('click', addName);
                input.addEventListener('keydown', (event) => {
                    if (event.key === 'Enter') {
                        event.preventDefault();
                        addName();
                    }
                });
                return { entry, names, list };
            };

            let editorCounter = 0;
            const createRestrictionEditor = (item) => {
                const editor = document.createElement('form');
                editor.className = 'dietary-restriction-edit-form';
                const currentDetails = item.querySelector('.dietary-restriction-details');
                const nameLabel = document.createElement('label');
                nameLabel.textContent = 'Restriction name';
                const nameInput = document.createElement('input');
                nameInput.className = 'dietary-restriction-edit-name';
                nameInput.type = 'text';
                nameInput.maxLength = 255;
                nameInput.required = true;
                nameInput.value = currentDetails.querySelector('.dietary-restriction-name').textContent;
                nameLabel.append(nameInput);

                const filterLabel = document.createElement('label');
                filterLabel.textContent = 'Ingredients to exclude';
                const filter = document.createElement('input');
                filter.className = 'dietary-restriction-ingredient-filter';
                filter.type = 'search';
                filter.placeholder = 'Filter ingredients';
                filter.id = `dietary-restriction-edit-filter-${editorCounter}`;
                filterLabel.htmlFor = filter.id;
                const picker = ingredientPicker.cloneNode(true);
                picker.removeAttribute('id');
                const selectedIds = new Set(
                    Array.from(item.querySelectorAll('.dietary-restriction-ingredient-id'))
                        .map((marker) => Number(marker.dataset.ingredientId))
                );
                picker.querySelectorAll('input[type="checkbox"]').forEach((checkbox) => {
                    checkbox.checked = selectedIds.has(Number(checkbox.value));
                });
                picker.querySelectorAll('.dietary-restriction-ingredient').forEach((option) => {
                    option.hidden = false;
                });

                const newIngredients = createNewIngredientEntry(
                    `dietary-restriction-edit-${editorCounter}`
                );
                editorCounter += 1;
                const actions = document.createElement('div');
                actions.className = 'dietary-restriction-editor-actions';
                const saveButton = document.createElement('button');
                saveButton.className = 'btn';
                saveButton.type = 'submit';
                saveButton.textContent = 'Save changes';
                const cancelButton = document.createElement('button');
                cancelButton.className = 'dietary-restriction-editor-cancel';
                cancelButton.type = 'button';
                cancelButton.textContent = 'Cancel';
                actions.append(saveButton, cancelButton);
                editor.append(nameLabel, filterLabel, filter, picker, newIngredients.entry, actions);
                editor.newIngredientNames = newIngredients.names;
                filter.addEventListener('input', () => updateIngredientVisibility(filter, picker));
                return editor;
            };

            const createEntry = createNewIngredientEntry('new-dietary-ingredient');
            document.getElementById('new-dietary-ingredient-entry').append(createEntry.entry);

            ingredientFilter.addEventListener('input', () => {
                updateIngredientVisibility(ingredientFilter, ingredientPicker);
            });

            restrictionForm.addEventListener('submit', async (event) => {
                event.preventDefault();
                const nameInput = document.getElementById('dietary-restriction-name');
                const submitButton = restrictionForm.querySelector('button[type="submit"]');
                const name = nameInput.value.trim();
                const ingredientIds = Array.from(
                    ingredientPicker.querySelectorAll('input[type="checkbox"]:checked')
                ).map((ingredient) => Number(ingredient.value));
                if (!name) {
                    showRestrictionStatus('Enter a dietary restriction name.', true);
                    nameInput.focus();
                    return;
                }

                submitButton.disabled = true;
                restrictionStatus.textContent = '';
                try {
                    const response = await fetch(restrictionForm.action, {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify({
                            dietaryRestrictionName: name,
                            ingredientIds,
                            ingredientNames: createEntry.names
                        })
                    });
                    if (!response.ok) {
                        const message = (await response.text()).trim();
                        throw new Error(message || 'Could not add the dietary restriction.');
                    }

                    const restriction = await response.json();
                    addIngredientsToCatalog(restriction);
                    restrictionList.append(createRestrictionItem(restriction));
                    restrictionEmpty.hidden = true;
                    restrictionForm.reset();
                    createEntry.names.length = 0;
                    createEntry.list.replaceChildren();
                    updateIngredientVisibility(ingredientFilter, ingredientPicker);
                    showRestrictionStatus('Dietary restriction added.', false);
                } catch (error) {
                    showRestrictionStatus(
                        error.message || 'Could not add the dietary restriction.',
                        true
                    );
                } finally {
                    submitButton.disabled = false;
                }
            });

            restrictionList.addEventListener('submit', async (event) => {
                const editor = event.target.closest('.dietary-restriction-edit-form');
                if (!editor) {
                    return;
                }
                event.preventDefault();
                const item = editor.closest('.dietary-restriction-item');
                const submitButton = editor.querySelector('button[type="submit"]');
                const name = editor.querySelector('.dietary-restriction-edit-name').value.trim();
                const ingredientIds = Array.from(
                    editor.querySelectorAll('.dietary-restriction-ingredients input:checked')
                ).map((checkbox) => Number(checkbox.value));
                submitButton.disabled = true;
                restrictionStatus.textContent = '';
                try {
                    const response = await fetch(
                        `${restrictionEndpoint}/${item.dataset.restrictionId}`,
                        {
                            method: 'PUT',
                            headers: { 'Content-Type': 'application/json' },
                            body: JSON.stringify({
                                dietaryRestrictionName: name,
                                ingredientIds,
                                ingredientNames: editor.newIngredientNames
                            })
                        }
                    );
                    if (!response.ok) {
                        const message = (await response.text()).trim();
                        throw new Error(message || 'Could not update the dietary restriction.');
                    }

                    const restriction = await response.json();
                    addIngredientsToCatalog(restriction);
                    const content = item.querySelector('.dietary-restriction-content');
                    content.querySelector('.dietary-restriction-details')
                        .replaceWith(createRestrictionDetails(
                            restriction.dietaryRestrictionName,
                            restriction.ingredientNames || []
                        ));
                    content.querySelectorAll('.dietary-restriction-ingredient-id')
                        .forEach((marker) => marker.remove());
                    (restriction.ingredientIds || []).forEach((ingredientId) => {
                        content.append(createIngredientIdMarker(ingredientId));
                    });
                    item.querySelector('.dietary-restriction-edit')
                        .setAttribute('aria-label', `Edit ${restriction.dietaryRestrictionName}`);
                    item.querySelector('.dietary-restriction-remove')
                        .setAttribute('aria-label', `Remove ${restriction.dietaryRestrictionName}`);
                    editor.remove();
                    showRestrictionStatus('Dietary restriction updated.', false);
                } catch (error) {
                    showRestrictionStatus(
                        error.message || 'Could not update the dietary restriction.',
                        true
                    );
                } finally {
                    submitButton.disabled = false;
                }
            });

            restrictionList.addEventListener('click', async (event) => {
                const editButton = event.target.closest('.dietary-restriction-edit');
                const cancelButton = event.target.closest('.dietary-restriction-editor-cancel');
                const removeButton = event.target.closest('.dietary-restriction-remove');

                if (cancelButton) {
                    const item = cancelButton.closest('.dietary-restriction-item');
                    cancelButton.closest('.dietary-restriction-edit-form').remove();
                    item.querySelector('.dietary-restriction-details').hidden = false;
                    return;
                }

                if (editButton) {
                    const item = editButton.closest('.dietary-restriction-item');
                    const existingEditor = item.querySelector('.dietary-restriction-edit-form');
                    if (existingEditor) {
                        existingEditor.remove();
                        item.querySelector('.dietary-restriction-details').hidden = false;
                    } else {
                        item.querySelector('.dietary-restriction-details').hidden = true;
                        item.querySelector('.dietary-restriction-content')
                            .append(createRestrictionEditor(item));
                    }
                    return;
                }

                if (!removeButton) {
                    return;
                }

                const item = removeButton.closest('.dietary-restriction-item');
                removeButton.disabled = true;
                restrictionStatus.textContent = '';
                try {
                    const response = await fetch(
                        `${restrictionEndpoint}/${item.dataset.restrictionId}`,
                        { method: 'DELETE' }
                    );
                    if (!response.ok) {
                        throw new Error('Could not remove the dietary restriction.');
                    }

                    item.remove();
                    if (restrictionList.children.length === 0) {
                        restrictionEmpty.hidden = false;
                    }
                    showRestrictionStatus('Dietary restriction removed.', false);
                } catch (error) {
                    showRestrictionStatus(
                        error.message || 'Could not remove the dietary restriction.',
                        true
                    );
                    removeButton.disabled = false;
                }
            });
