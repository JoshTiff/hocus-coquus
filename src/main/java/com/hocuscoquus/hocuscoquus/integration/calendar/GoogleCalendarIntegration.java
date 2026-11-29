package com.hocuscoquus.hocuscoquus.integration.calendar;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class GoogleCalendarIntegration implements CalendarIntegration {
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final RestClient client;

    public GoogleCalendarIntegration(
            @Value("${GOOGLE_CALENDAR_CLIENT_ID:}") String clientId,
            @Value("${GOOGLE_CALENDAR_CLIENT_SECRET:}") String clientSecret,
            @Value("${GOOGLE_CALENDAR_REDIRECT_URI:}") String redirectUri) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(5));
        requests.setReadTimeout(Duration.ofSeconds(15));
        this.client = RestClient.builder().requestFactory(requests).build();
    }

    @Override
    public URI getAuthorizationUrl(String state) {
        if (clientId.isBlank() || clientSecret.isBlank() || redirectUri.isBlank()) {
            throw new IllegalStateException("Google Calendar credentials are missing from the app configuration.");
        }
        return UriComponentsBuilder.fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", "https://www.googleapis.com/auth/calendar.app.created")
                .queryParam("state", state)
                .build().encode().toUri();
    }

    @Override
    public String createCalendar(String authorizationCode, String calendarName) {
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
        CreatedCalendar calendar = client.post().uri("https://www.googleapis.com/calendar/v3/calendars")
                .headers(headers -> headers.setBearerAuth(token.value()))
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
}
