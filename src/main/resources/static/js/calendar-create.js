            const form = document.getElementById('calendar-create-form');
            const errorMessage = document.getElementById('calendar-create-error');
            const submitButton = form.querySelector('button[type="submit"]');

            form.addEventListener('submit', async (event) => {
                event.preventDefault();
                if (submitButton.disabled) {
                    return;
                }
                submitButton.disabled = true;
                errorMessage.hidden = true;

                try {
                    const fields = new FormData(form);
                    const response = await fetch(form.action, {
                        method: 'POST',
                        headers: {
                            'Content-Type': 'application/json',
                            'Accept': 'application/json'
                        },
                        body: JSON.stringify({
                            calendarName: fields.get('calendarName'),
                            description: fields.get('description')
                        })
                    });

                    if (response.status === 201) {
                        const { calendarId } = await response.json();
                        const calendarUrl = new URL(form.dataset.calendarUrl, window.location.href);
                        calendarUrl.searchParams.set('calendarId', calendarId);
                        window.location.assign(calendarUrl.href);
                        return;
                    }

                    if (response.status === 400) {
                        const { message } = await response.json();
                        throw new Error(message || 'Check your calendar details and try again.');
                    }
                    throw new Error('Could not create the calendar. Please try again.');
                } catch (error) {
                    errorMessage.textContent = error.message;
                    errorMessage.hidden = false;
                    submitButton.disabled = false;
                }
            });
