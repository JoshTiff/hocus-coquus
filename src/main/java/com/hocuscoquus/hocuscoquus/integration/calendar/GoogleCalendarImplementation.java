package com.hocuscoquus.hocuscoquus.integration.calendar;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class GoogleCalendarImplementation implements CalendarIntegrationAbstraction {
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final RestClient client;

    public GoogleCalendarImplementation(
            @Value("${GOOGLE_CALENDAR_CLIENT_ID:}") String clientId,
            @Value("${GOOGLE_CALENDAR_CLIENT_SECRET:}") String clientSecret,
            @Value("${GOOGLE_CALENDAR_REDIRECT_URI:}") String redirectUri,
            @Qualifier("googleCalendarClient") RestClient client) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.client = client;
    }

    @Bean
    static RestClient googleCalendarClient() {
        var requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).build());
        requests.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(requests).build();
    }

    @Override
    public URI authorize(String state) {
        if (clientId.isBlank() || clientSecret.isBlank() || redirectUri.isBlank()) {
            throw new IllegalStateException("Google Calendar credentials are missing from the app configuration.");
        }
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("prompt", "select_account")
                .queryParam("scope", "https://www.googleapis.com/auth/calendar.app.created")
                .queryParam("state", state)
                .build().encode().toUri();
    }

    @Override
    public String exchangeCode(String authorizationCode) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("code", authorizationCode);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");
        AccessToken token = client.post().uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
                .retrieve().body(AccessToken.class);
        if (token == null || token.value() == null || token.value().isBlank()) {
            throw new RestClientException("Google did not return an access token.");
        }
        return token.value();
    }

    @Override
    public String connect(String accessToken, String calendarName) {
        CreatedCalendar calendar = client.post().uri("https://www.googleapis.com/calendar/v3/calendars")
                .headers(headers -> headers.setBearerAuth(accessToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("summary", "Hocus Coquus - " + calendarName))
                .retrieve().body(CreatedCalendar.class);
        if (calendar == null || calendar.id() == null || calendar.id().isBlank()) {
            throw new RestClientException("Google did not return a calendar ID.");
        }
        return calendar.id();
    }

    private record AccessToken(@JsonProperty("access_token") String value) {}
    private record CreatedCalendar(String id) {}

    @Override
    public SyncResult sync(String accessToken, String googleCalendarId, long calendarId, List<CalendarEntryResponse> entries) {
        var events = client.mutate()
                .baseUrl("https://www.googleapis.com/calendar/v3/calendars/{calendar}/events")
                .defaultUriVariables(Map.of("calendar", googleCalendarId))
                .defaultHeaders(headers -> headers.setBearerAuth(accessToken)).build();
        return new GoogleCalendarEventSync(events).sync(calendarId, entries);
    }
}
