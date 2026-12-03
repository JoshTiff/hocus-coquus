package com.hocuscoquus.hocuscoquus;

import java.time.Instant;
import java.util.List;

import com.hocuscoquus.hocuscoquus.controller.GoogleCalendarController;
import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationAbstract.SyncResult;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationFactory;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationGoogle;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse.RecipeSummary;
import com.hocuscoquus.hocuscoquus.service.CalendarService;
import com.hocuscoquus.hocuscoquus.service.export.calendar.CalendarExportFactory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.web.util.UriComponentsBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GoogleCalendarSyncTest {
    private static final String BASE = "https://www.googleapis.com/calendar/v3/calendars/google-id/events";
    private static final Instant START = Instant.parse("2026-12-01T23:00:00Z");
    private final CalendarIntegrationGoogle integration;
    private final MockRestServiceServer google;

    GoogleCalendarSyncTest() {
        var builder = RestClient.builder();
        google = MockRestServiceServer.bindTo(builder).build();
        integration = new CalendarIntegrationGoogle("client", "secret", "callback", builder.build());
    }

    @Test
    void reconcilesAllPagesIncludingEmptyAndRemovedEntries() {
        google.expect(requestTo(BASE + "?privateExtendedProperty=hcCalendar%3D2"))
                .andExpect(header("Authorization", "Bearer token"))
                .andRespond(withSuccess("""
                        {"nextPageToken":"more","items":[
                          {"id":"existing","summary":"Old title","extendedProperties":{"private":{"hcCalendar":"2","hcEntry":"3"}}},
                          {"id":"empty","extendedProperties":{"private":{"hcCalendar":"2","hcEntry":"4"}}}]}
                        """, MediaType.APPLICATION_JSON));
        google.expect(requestTo(BASE + "?privateExtendedProperty=hcCalendar%3D2&pageToken=more"))
                .andRespond(withSuccess("""
                        {"items":[{"id":"removed","extendedProperties":{"private":{"hcCalendar":"2","hcEntry":"8"}}},
                                  {"id":"personal","summary":"Lunch with friends"}]}
                        """, MediaType.APPLICATION_JSON));
        google.expect(requestTo(BASE + "/existing")).andExpect(method(HttpMethod.PATCH))
                .andExpect(content().json("""
                        {"summary":"Rice, Soup","start":{"dateTime":"2026-12-01T23:00:00Z"},
                         "end":{"dateTime":"2026-12-01T23:30:00Z"}}
                        """)).andRespond(withSuccess());
        google.expect(requestTo(BASE + "/empty")).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());
        google.expect(requestTo(BASE + "/removed")).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());
        google.expect(requestTo(BASE)).andExpect(method(HttpMethod.POST)).andExpect(content().json("""
                        {"summary":"Pasta","start":{"dateTime":"2026-12-01T23:00:00Z"},
                         "end":{"dateTime":"2026-12-01T23:30:00Z"},
                         "extendedProperties":{"private":{"hcCalendar":"2","hcEntry":"5"}}}
                        """)).andRespond(withSuccess());
        var entries = List.of(new CalendarEntryResponse(3, 2, START, List.of(new RecipeSummary(1,"Soup"), new RecipeSummary(2,"Rice"))),
                new CalendarEntryResponse(4, 2, START, List.of()),
                new CalendarEntryResponse(5, 2, START, List.of(new RecipeSummary(3,"Pasta"))));
        assertEquals(new SyncResult(1, 1, 2), integration.sync("token", "google-id", 2, entries));
        google.verify();
    }

    @Test
    void unchangedMealInGooglesLocalTimeNeedsNoWrites() {
        google.expect(requestTo(BASE + "?privateExtendedProperty=hcCalendar%3D2")).andRespond(withSuccess("""
                {"items":[{"id":"existing","summary":"Rice","start":{"dateTime":"2026-12-01T17:00:00-06:00"},
                  "end":{"dateTime":"2026-12-01T17:30:00-06:00"},"extendedProperties":{"private":{"hcCalendar":"2","hcEntry":"3"}}}]}
                """, MediaType.APPLICATION_JSON));
        var entries = List.of(new CalendarEntryResponse(3, 2, START, List.of(new RecipeSummary(2,"Rice"))));
        assertEquals(new SyncResult(0, 0, 0), integration.sync("token", "google-id", 2, entries));
        google.verify();
    }

    @Test
    void alreadyLinkedCalendarAuthorizesOnceThenReusesTokenForSync() {
        var account = new Account();
        account.setAccountId(7L);
        var user = new AccountDetails(account);
        var calendar = new Calendar();
        calendar.setAccount(account);
        calendar.setGoogleCalendarId("google-id");
        var calendars = spy(new CalendarService(new CalendarIntegrationFactory(integration), mock(CalendarExportFactory.class)));
        doReturn(calendar).when(calendars).getCalendarForAccount(2L, 7L);
        var entities = mock(EntityManager.class);
        when(entities.find(Calendar.class, 2L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(calendar);
        ReflectionTestUtils.setField(calendars, "entityManager", entities);
        google.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andRespond(withSuccess("{\"access_token\":\"session-token\"}", MediaType.APPLICATION_JSON));
        String eventsUrl = BASE + "?privateExtendedProperty=hcCalendar%3D2";
        google.expect(requestTo(eventsUrl)).andExpect(header("Authorization", "Bearer session-token"))
                .andRespond(withSuccess("""
                        {"items":[{"id":"removed","extendedProperties":{"private":{"hcCalendar":"2","hcEntry":"8"}}}]}
                        """, MediaType.APPLICATION_JSON));
        google.expect(requestTo(BASE + "/removed")).andExpect(method(HttpMethod.DELETE)).andRespond(withSuccess());
        google.expect(requestTo(eventsUrl)).andExpect(header("Authorization", "Bearer session-token"))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        var controller = new GoogleCalendarController(calendars);
        var session = new MockHttpSession();
        var redirect = new RedirectAttributesModelMap();
        String url = controller.sync(2L, user, session, redirect);
        var auth = UriComponentsBuilder.fromUriString(url.substring("redirect:".length())).build();
        String state = auth.getQueryParams().getFirst("state");
        assertNotNull(state);
        assertEquals("redirect:/calendar?calendarId=2", controller.callback(state, "code", null, user, session, redirect));
        assertEquals("Sync complete. Created 0, updated 0, removed 1.", redirect.getFlashAttributes().get("googleMessage"));
        assertEquals("redirect:/calendar?calendarId=2", controller.sync(2L, user, session, redirect));
        assertEquals("Sync complete. Created 0, updated 0, removed 0.", redirect.getFlashAttributes().get("googleMessage"));
        google.verify();
    }
}
