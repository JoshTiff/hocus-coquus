// Add Note Form

const recipeNoteForm = document.getElementById('add-note-form');
if (recipeNoteForm) {
    const recipeNoteContent = document.getElementById('recipe-note-content');
    const recipeNoteSubmitButton = document.getElementById('recipe-note-add-button');
    const recipeNoteStatus = document.getElementById('recipe-note-status');
    const recipeNoteError = document.getElementById('recipe-note-error');
    const recipeId = Number(recipeNoteForm.dataset.recipeId);
    recipeNoteForm.addEventListener('submit', async (event) => {
        event.preventDefault();
        if (recipeNoteSubmitButton.disabled) {
            return;
        }
        recipeNoteSubmitButton.disabled = true;
        recipeNoteStatus.textContent = 'Preparing your recipe note...';
        recipeNoteError.hidden = true;

        try {
            const response = await fetch('/api/recipe-note/create', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json'
                },
                body: JSON.stringify({
                    recipeId: recipeId,
                    message: recipeNoteContent.value
                })
            });

            if (!response.ok) {
                if (response.status === 404) {
                    throw new Error('This recipe could not be found.');
                }
                throw new Error('Could not add the recipe note.');
            }
            window.location.reload();
            recipeNoteStatus.textContent = 'Recipe note added!';
        } catch (error) {
            recipeNoteStatus.textContent = '';
            recipeNoteError.textContent = error.message || 'Could not add the recipe note.';
            recipeNoteError.hidden = false;
        } finally { // button is re-enabled after success or failure, so can retry
            recipeNoteSubmitButton.disabled = false;
        }
    });
}

// Delete Note

const recipeNoteList = document.getElementById('recipe-note-list');
if (recipeNoteList) {
    recipeNoteList.addEventListener('click', async (event) => {
        const removeButton = event.target.closest('.recipe-note-delete');
        if (!removeButton) {
            return;
        }
        const item = removeButton.closest('li');
        const noteID = Number(item.dataset.recipeNoteId);
        var success = false;
        try {
            const response = await fetch(`/api/recipe-note/delete/${noteID}`, {
                method: 'DELETE',
            });

            if (!response.ok) {
                throw new Error('Could not delete the recipe note.');
            } else {
                success = true;
            }
        } catch (error) {
            console.log(error);
        }
        if (success) {
            const list = item.parentElement;
            item.remove()
            if (list.childElementCount == 0) {
                list.remove();
            }
            item.querySelector(".recipe-note-buttons").hidden = true;
        }
    });
}

// Update Note
if (recipeNoteList) {
    recipeNoteList.addEventListener('click', async (event) => {
        const updateButton = event.target.closest('.recipe-note-update');
        if (!updateButton) {
            return;
        }
        const item = updateButton.closest('li');
        const noteID = Number(item.dataset.recipeNoteId);
        const list = item.parentElement;
        const recipe_note = item.querySelector("span");
        const textfield = item.querySelector(".recipe-note-update-textfield");
        if (!textfield.hidden) {
            // Check if update is needed before submitting PUT request.
            if (textfield.value != recipe_note.textContent) {
                var success = false;
                try {
                    const response = await fetch('/api/recipe-note/update', {
                        method: 'PUT',
                        headers: {
                            'Content-Type': 'application/json'
                        },
                        body: JSON.stringify({
                            recipeNoteId: noteID,
                            message: textfield.value
                        })
                    });

                    if (!response.ok) {
                        throw new Error('Could not update the recipe note.');
                    } else {
                        success = true;
                    }
                } catch (error) {
                    console.log(error);
                }
                if (success) {
                    recipe_note.textContent = textfield.value;
                }
            }
        }
        recipe_note.hidden = !recipe_note.hidden;
        textfield.hidden = !textfield.hidden;
    });
}

// Show/Hide Recipe Note Buttons
if (recipeNoteList) {
    recipeNoteList.addEventListener('click', async (event) => {
        const recipe_note_listitem = event.target.closest('.recipe-note-listitem');
        if (!recipe_note_listitem) {
            return;
        }
        const recipe_note = recipe_note_listitem.querySelector('.recipe-note');
        const textfield = recipe_note_listitem.querySelector(".recipe-note-update-textfield");
        const buttons = recipe_note_listitem.querySelector(".recipe-note-buttons");
        // Only invert the state of the recipe note buttons menu if the text field is hidden.
        if (textfield.hidden) {
            buttons.hidden = !buttons.hidden;
        }
    });
}