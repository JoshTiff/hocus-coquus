document.querySelectorAll('.liked-recipe-remove').forEach((button) => {
    button.addEventListener('click', async () => {
        button.disabled = true;
        try {
            const response = await fetch(button.dataset.reactionUrl, {
                method: 'DELETE'
            });
            if (!response.ok) {
                throw new Error('Could not remove this liked recipe.');
            }
            window.location.reload();
        } catch (error) {
            button.disabled = false;
            button.title = error.message;
        }
    });
});
