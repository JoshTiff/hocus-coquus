package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.hocuscoquus.hocuscoquus.controller.GoogleCalendarController;
import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationFactory;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationGoogle;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationType;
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

class GoogleCalendarCreationTest {

    @Test
    void factoryReturnsConfiguredGoogleIntegration() {
        var integration = mock(CalendarIntegrationGoogle.class);
        var factory = new CalendarIntegrationFactory(integration);

        assertSame(integration, factory.getIntegration(CalendarIntegrationType.GOOGLE));
    }

    @Test
    void consentCreatesOneCalendarAndConsumesTheState() {
        var calendar = new Calendar();
        var account = new Account();
        account.setAccountId(1L);
        calendar.setAccount(account);
        calendar.setCalendarName("Weekly Meals");
        var user = new AccountDetails(account);
        var builder = RestClient.builder();
        var google = MockRestServiceServer.bindTo(builder).build();
        var integration = new CalendarIntegrationGoogle("client", "secret", "http://localhost:8080/api/calendar/google/callback", builder.build());
        var service = spy(new CalendarService(new CalendarIntegrationFactory(integration), mock(CalendarExportFactory.class)));
        doReturn(calendar).when(service).getCalendarForAccount(2L, 1L);
        var entities = mock(EntityManager.class);
        when(entities.find(Calendar.class, 2L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(calendar);
        ReflectionTestUtils.setField(service, "entityManager", entities);

        google.expect(requestTo("https://oauth2.googleapis.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().formDataContains(java.util.Map.of("code", "test-code", "grant_type", "authorization_code")))
                .andRespond(withSuccess("{\"access_token\":\"test-token\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
        google.expect(requestTo("https://www.googleapis.com/calendar/v3/calendars"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-token"))
                .andExpect(content().json("{\"summary\":\"Hocus Coquus - Weekly Meals\"}"))
                .andRespond(withSuccess("{\"id\":\"remote-id\",\"kind\":\"calendar#calendar\"}", MediaType.APPLICATION_JSON));

        var controller = new GoogleCalendarController(service);
        var session = new MockHttpSession();
        var redirect = new RedirectAttributesModelMap();
        String url = controller.connect(2L, user, session, redirect);
        var authorization = UriComponentsBuilder.fromUriString(url.substring("redirect:".length())).build();
        String state = authorization.getQueryParams().getFirst("state");
        assertEquals("accounts.google.com", authorization.getHost());
        assertNotNull(state);
        assertEquals("redirect:/calendar", controller.callback("wrong", "test-code", null, user, session, redirect));
        assertNull(calendar.getGoogleCalendarId());
        assertEquals("redirect:/calendar?calendarId=2", controller.callback(state, "test-code", null, user, session, redirect));
        assertEquals("remote-id", calendar.getGoogleCalendarId());
        assertEquals("redirect:/calendar", controller.callback(state, "test-code", null, user, session, redirect));
        assertEquals("redirect:/calendar?calendarId=2", controller.connect(2L, user, session, redirect));
        google.verify();
    }
}
