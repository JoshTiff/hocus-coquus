            const browseSearchForm = document.getElementById('browse-search-form');
            if (browseSearchForm) {
                const searchType = document.getElementById('browse-search-type');
                const searchInput = document.getElementById('browse-search-input');
                const includePantry = document.getElementById('browse-include-pantry');
                const dietaryOptions = document.getElementById('browse-dietary-options');
                const dietaryRestrictionList = document.getElementById('browse-dietary-restrictions');
                const dietaryRestrictions = Array.from(
                    dietaryRestrictionList.querySelectorAll('input[name="dietaryRestrictionIds"]')
                );
                const selectAllRestrictions = document.getElementById('browse-dietary-select-all');
                const searchMessage = document.getElementById('browse-search-message');
                const isAuthenticated = browseSearchForm.dataset.authenticated === 'true';
                const hasRestrictions = browseSearchForm.dataset.hasRestrictions === 'true';

                const showSearchMessage = (message, linkText, linkUrl) => {
                    searchMessage.replaceChildren(document.createTextNode(message));
                    if (linkText && linkUrl) {
                        searchMessage.append(document.createTextNode(' '));
                        const link = document.createElement('a');
                        link.href = linkUrl;
                        link.textContent = linkText;
                        searchMessage.append(link);
                    }
                    searchMessage.hidden = false;
                };

                const updateSearchControls = (showMessage) => {
                    const selectedType = searchType.value;
                    const dietarySearch = selectedType === 'DIETARY_RESTRICTION';
                    const loginRequired = !isAuthenticated && dietarySearch;
                    const ingredientSearch = selectedType === 'INGREDIENTS';
                    includePantry.labels[0].hidden = !ingredientSearch;
                    includePantry.disabled = !ingredientSearch;
                    searchInput.placeholder = ingredientSearch ? 'Ingredients, separated by commas' : 'Search recipes';
                    searchInput.disabled = dietarySearch;
                    searchInput.classList.toggle('browse-search-input-disabled', searchInput.disabled);
                    dietaryOptions.hidden = !dietarySearch || !isAuthenticated;

                    if (!showMessage) {
                        return;
                    }
                    searchMessage.hidden = true;
                    if (loginRequired) {
                        showSearchMessage(
                            'You must be logged in to use this feature.',
                            'Log in',
                            browseSearchForm.dataset.loginUrl
                        );
                    } else if (dietarySearch && !hasRestrictions) {
                        showSearchMessage(
                            'You must have at least one dietary restriction saved to your account.',
                            'Add dietary restrictions',
                            browseSearchForm.dataset.accountUrl
                        );
                    }
                };

                const updateSelectAllState = () => {
                    const selectedCount = dietaryRestrictions.filter((restriction) => restriction.checked).length;
                    selectAllRestrictions.checked = dietaryRestrictions.length > 0
                        && selectedCount === dietaryRestrictions.length;
                    selectAllRestrictions.indeterminate = selectedCount > 0
                        && selectedCount < dietaryRestrictions.length;
                    selectAllRestrictions.disabled = dietaryRestrictions.length === 0;
                };

                selectAllRestrictions.addEventListener('change', () => {
                    dietaryRestrictions.forEach((restriction) => {
                        restriction.checked = selectAllRestrictions.checked;
                    });
                    updateSelectAllState();
                });
                dietaryRestrictions.forEach((restriction) => {
                    restriction.addEventListener('change', updateSelectAllState);
                });
                updateSelectAllState();

                searchType.addEventListener('change', () => updateSearchControls(true));
                browseSearchForm.addEventListener('submit', (event) => {
                    const selectedType = searchType.value;
                    if (selectedType === 'INGREDIENTS' && includePantry.checked && !isAuthenticated) {
                        event.preventDefault();
                        const url = new URL(browseSearchForm.action);
                        url.search = new URLSearchParams(new FormData(browseSearchForm)).toString();
                        try {
                            const pantry = JSON.parse(sessionStorage.getItem('hocus-coquus.guest-pantry') || '[]');
                            pantry.forEach((ingredient) => url.searchParams.append('ingredient', ingredient.name));
                        } catch {
                            showSearchMessage('Could not read your temporary pantry. Open the home page to restore it.');
                            return;
                        }
                        window.location.assign(url);
                    } else if (selectedType === 'DIETARY_RESTRICTION' && (!isAuthenticated || !hasRestrictions)) {
                        event.preventDefault();
                        updateSearchControls(true);
                        return;
                    }
                });
                updateSearchControls(false);
            }
