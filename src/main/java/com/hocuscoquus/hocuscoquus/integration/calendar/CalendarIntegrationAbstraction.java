package com.hocuscoquus.hocuscoquus.integration.calendar;

import java.net.URI;
import java.util.List;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse;

public interface CalendarIntegrationAbstraction {
    /** Returns the URL where the user can authorize access. */
    URI authorize(String state);

    String exchangeCode(String authorizationCode);

    /** Creates the external calendar and returns its ID for the local meal plan. */
    String connect(String accessToken, String calendarName);

    SyncResult sync(String accessToken, String googleCalendarId, long calendarId, List<CalendarEntryResponse> entries);

    record SyncResult(int created, int updated, int removed) {}
}
