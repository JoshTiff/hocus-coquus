package com.hocuscoquus.hocuscoquus.controller;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationAbstraction;
import com.hocuscoquus.hocuscoquus.service.CalendarService;

@Controller
@RequestMapping("/api/calendar")
public class GoogleCalendarController {
    private static final String PENDING = "googleCalendarAuthorization";
    private final CalendarService calendars;
    private final CalendarIntegrationAbstraction integration;

    public GoogleCalendarController(CalendarService calendars, CalendarIntegrationAbstraction integration) {
        this.calendars = calendars;
        this.integration = integration;
    }

    @PostMapping("/{calendarId}/google/connect")
    public String connect(@PathVariable long calendarId, @AuthenticationPrincipal AccountDetails user,
            HttpSession session, RedirectAttributes redirect) {
        Calendar calendar = calendars.getCalendarForAccount(calendarId, user.getAccountId());
        if (calendar == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Calendar not found");
        }
        if (calendar.getGoogleCalendarId() != null) {
            return calendarPage(calendarId);
        }
        return authorize(calendarId, user.getAccountId(), false, session, redirect);
    }

    @PostMapping("/{calendarId}/google/sync")
    public String sync(@PathVariable long calendarId, @AuthenticationPrincipal AccountDetails user,
            HttpSession session, RedirectAttributes redirect) {
        long accountId = user.getAccountId();
        var calendar = calendars.getCalendarForAccount(calendarId, accountId);
        if (calendar == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Calendar not found");
        }
        if (calendar.getGoogleCalendarId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Create the Google calendar first.");
        }
        String key = tokenKey(accountId, calendarId);
        String token = (String) session.getAttribute(key);
        if (token != null) {
            try {
                syncMeals(accountId, calendarId, token, redirect);
                return calendarPage(calendarId);
            } catch (RestClientResponseException ex) {
                if (ex.getStatusCode().value() != 401) {
                    session.removeAttribute(key);
                    return syncError(calendarId, redirect);
                }
                session.removeAttribute(key);
            } catch (RestClientException ex) {
                return syncError(calendarId, redirect);
            }
        }
        return authorize(calendarId, accountId, true, session, redirect);
    }

    private String authorize(long calendarId, long accountId, boolean sync, HttpSession session, RedirectAttributes redirect) {
        String state = UUID.randomUUID().toString();
        URI url;
        try {
            url = integration.authorize(state);
        } catch (IllegalStateException ex) {
            redirect.addFlashAttribute("googleMessage", ex.getMessage());
            return calendarPage(calendarId);
        }
        session.setAttribute(PENDING, new Authorization(state, accountId, calendarId, Instant.now().plusSeconds(600), sync));
        return "redirect:" + url;
    }

    @GetMapping("/google/callback")
    public String callback(@RequestParam(required = false) String state,
            @RequestParam(required = false) String code, @RequestParam(required = false) String error,
            @AuthenticationPrincipal AccountDetails user, HttpSession session, RedirectAttributes redirect) {
        Authorization pending;
        synchronized (WebUtils.getSessionMutex(session)) {
            pending = (Authorization) session.getAttribute(PENDING);
            if (pending == null || !pending.state().equals(state) || pending.accountId() != user.getAccountId()
                    || Instant.now().isAfter(pending.expires())) {
                redirect.addFlashAttribute("googleMessage", "This Google connection request expired or is invalid. Start again.");
                return "redirect:/calendar";
            }
            session.removeAttribute(PENDING);
        }
        if (error != null || code == null || code.isBlank()) {
            redirect.addFlashAttribute("googleMessage", "Google authorization was not completed.");
        } else {
            try {
                String token = integration.exchangeCode(code);
                if (pending.sync()) {
                    syncMeals(pending.accountId(), pending.calendarId(), token, redirect);
                } else {
                    calendars.linkGoogleCalendar(pending.accountId(), pending.calendarId(), token, integration);
                    redirect.addFlashAttribute("googleMessage", "Your Google calendar is ready.");
                }
                session.setAttribute(tokenKey(pending.accountId(), pending.calendarId()), token);
            } catch (RestClientException ex) {
                if (pending.sync()) {
                    return syncError(pending.calendarId(), redirect);
                }
                redirect.addFlashAttribute("googleMessage", "Google could not confirm calendar creation. Check Google Calendar before trying again.");
            }
        }
        return calendarPage(pending.calendarId());
    }

    private String calendarPage(long calendarId) {
        return "redirect:/calendar?calendarId=" + calendarId;
    }

    private void syncMeals(long accountId, long calendarId, String token, RedirectAttributes redirect) {
        var result = calendars.syncGoogleCalendar(accountId, calendarId, token, integration);
        redirect.addFlashAttribute("googleMessage", "Sync complete. Created %d, updated %d, removed %d."
                .formatted(result.created(), result.updated(), result.removed()));
    }

    private String syncError(long calendarId, RedirectAttributes redirect) {
        redirect.addFlashAttribute("googleMessage", "Sync could not finish. Retry with the Google account that owns this calendar.");
        return calendarPage(calendarId);
    }

    private String tokenKey(long accountId, long calendarId) {
        return "googleCalendarToken." + accountId + "." + calendarId;
    }

    private record Authorization(String state, long accountId, long calendarId, Instant expires, boolean sync) {}
}
