package com.hocuscoquus.hocuscoquus.integration.calendar;

import java.net.URI;

public interface CalendarIntegration {
    URI getAuthorizationUrl(String state);

    String createCalendar(String authorizationCode, String calendarName);
}
