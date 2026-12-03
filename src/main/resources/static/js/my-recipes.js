const myRecipeList = document.getElementById('myRecipeList');
const myRecipesEmpty = document.getElementById('myRecipesEmpty');
const myRecipesError = document.getElementById('myRecipesError');

if (myRecipeList) {
    myRecipeList.addEventListener('click', async (event) => {
        const deleteButton = event.target.closest('.my-recipe-delete');
        if (!deleteButton) {
            return;
        }

        if (!window.confirm('Are you sure you want to delete this recipe? This action cannot be undone.')) {
            return;
        }

        myRecipesError.hidden = true;
        deleteButton.disabled = true;
        try {
            const response = await fetch(deleteButton.dataset.deleteUrl, { method: 'DELETE' });
            if (response.status !== 204) {
                throw new Error('Recipe deletion failed');
            }

            deleteButton.closest('.my-recipe-item').remove();
            if (myRecipeList.children.length === 0) {
                myRecipeList.hidden = true;
                myRecipesEmpty.hidden = false;
            }
        } catch (error) {
            myRecipesError.textContent = 'Unable to delete recipe. Please try again.';
            myRecipesError.hidden = false;
            deleteButton.disabled = false;
        }
    });
}
