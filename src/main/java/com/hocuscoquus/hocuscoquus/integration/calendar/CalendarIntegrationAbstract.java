package com.hocuscoquus.hocuscoquus.integration.calendar;

import java.net.URI;
import java.util.List;

import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse;

/** Operations used to link a meal plan to an external calendar and sync its entries. */
public abstract class CalendarIntegrationAbstract {
    /** Returns the URL where the user can authorize access. */
    public abstract URI authorize(String state);

    public abstract String exchangeCode(String authorizationCode);

    /** Creates the external calendar and returns its ID for the local meal plan. */
    public abstract String connect(String accessToken, String calendarName);

    public abstract SyncResult sync(String accessToken, String remoteCalendarId, long calendarId,
            List<CalendarEntryResponse> entries);

    public record SyncResult(int created, int updated, int removed) {}
}
