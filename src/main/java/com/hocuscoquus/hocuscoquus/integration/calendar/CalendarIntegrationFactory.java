package com.hocuscoquus.hocuscoquus.integration.calendar;

import org.springframework.stereotype.Component;

@Component
public class CalendarIntegrationFactory {
    private final CalendarIntegrationGoogle googleCalendar;

    public CalendarIntegrationFactory(CalendarIntegrationGoogle googleCalendar) {
        this.googleCalendar = googleCalendar;
    }

    public CalendarIntegrationAbstract getIntegration(CalendarIntegrationType type) {
        return switch (type) {
            case GOOGLE -> googleCalendar;
        };
    }
}
