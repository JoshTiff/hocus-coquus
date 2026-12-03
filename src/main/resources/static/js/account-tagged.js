const deleteButton = document.getElementById('delete-tag-button');
deleteButton.addEventListener('click', async () => {
    if (!confirm('Delete this tag from your account?')) {
        return;
    }
    deleteButton.disabled = true;
    try {
        const response = await fetch(deleteButton.dataset.deleteUrl, {
            method: 'DELETE'
        });
        if (!response.ok) {
            throw new Error('Could not delete this tag.');
        }
        window.location.href = deleteButton.dataset.redirectUrl;
    } catch (error) {
        deleteButton.disabled = false;
        deleteButton.title = error.message;
    }
});