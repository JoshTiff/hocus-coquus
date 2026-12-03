package com.hocuscoquus.hocuscoquus.integration.calendar;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationAbstract.SyncResult;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Reconciles only the Google events tagged with this local meal plan's ID. */
final class GoogleCalendarEventSync {
    private final RestClient events;

    GoogleCalendarEventSync(RestClient events) {
        this.events = events;
    }

    SyncResult sync(long calendarId, List<CalendarEntryResponse> entries) {
        var desired = new LinkedHashMap<String, Meal>();
        for (var entry : entries) {
            if (!entry.recipes().isEmpty()) {
                String names = entry.recipes().stream().map(CalendarEntryResponse.RecipeSummary::recipeName)
                        .sorted().collect(Collectors.joining(", "));
                desired.put(Long.toString(entry.calendarEntryId()), new Meal(names, new EventTime(entry.dateTime()),
                        new EventTime(entry.dateTime().plusSeconds(1800))));
            }
        }

        int updated = 0;
        int removed = 0;
        for (RemoteEvent event : listManagedEvents(calendarId)) {
            var tags = event.extendedProperties();
            if (tags == null || tags.values() == null ||
                    !Long.toString(calendarId).equals(tags.values().get("hcCalendar"))) {
                continue;
            }
            Meal meal = desired.remove(tags.values().get("hcEntry"));
            if (meal == null) {
                events.delete().uri("/{id}", Map.of("id", event.id())).retrieve().toBodilessEntity();
                removed++;
            } else if (!meal.equals(new Meal(event.summary(), event.start(), event.end()))) {
                events.patch().uri("/{id}", Map.of("id", event.id())).contentType(MediaType.APPLICATION_JSON)
                        .body(meal).retrieve().toBodilessEntity();
                updated++;
            }
        }
        for (var entry : desired.entrySet()) {
            Meal meal = entry.getValue();
            var tags = Map.of("hcCalendar", Long.toString(calendarId), "hcEntry", entry.getKey());
            events.post().uri("").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("summary", meal.summary(), "start", meal.start(), "end", meal.end(),
                            "extendedProperties", Map.of("private", tags)))
                    .retrieve().toBodilessEntity();
        }
        return new SyncResult(desired.size(), updated, removed);
    }

    private List<RemoteEvent> listManagedEvents(long calendarId) {
        List<RemoteEvent> result = new ArrayList<>();
        String page = null;
        do {
            String pageToken = page;
            var response = events.get().uri(builder -> {
                builder.queryParam("privateExtendedProperty", "hcCalendar=" + calendarId);
                if (pageToken != null) {
                    builder.queryParam("pageToken", "{pageToken}");
                    return builder.build(Map.of("pageToken", pageToken));
                }
                return builder.build();
            }).retrieve().body(EventPage.class);
            if (response == null || response.items() == null) {
                throw new RestClientException("Google did not return the calendar events.");
            }
            result.addAll(response.items());
            page = response.nextPageToken();
        } while (page != null && !page.isEmpty());
        return result;
    }

    private record EventTime(Instant dateTime) {}
    private record Meal(String summary, EventTime start, EventTime end) {}
    private record ExtendedProperties(@JsonProperty("private") Map<String, String> values) {}
    private record RemoteEvent(String id, String summary, EventTime start, EventTime end,
                               ExtendedProperties extendedProperties) {}
    private record EventPage(List<RemoteEvent> items, String nextPageToken) {}
}
