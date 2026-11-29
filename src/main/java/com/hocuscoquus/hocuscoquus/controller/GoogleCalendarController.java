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
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegration;
import com.hocuscoquus.hocuscoquus.service.CalendarService;

@Controller
@RequestMapping("/api/calendar")
public class GoogleCalendarController {
    private static final String PENDING = "googleCalendarAuthorization";
    private final CalendarService calendars;
    private final CalendarIntegration integration;

    public GoogleCalendarController(CalendarService calendars, CalendarIntegration integration) {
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
        String state = UUID.randomUUID().toString();
        URI url;
        try {
            url = integration.getAuthorizationUrl(state);
        } catch (IllegalStateException ex) {
            redirect.addFlashAttribute("googleMessage", ex.getMessage());
            return calendarPage(calendarId);
        }
        session.setAttribute(PENDING, new Authorization(state, user.getAccountId(), calendarId,
                Instant.now().plusSeconds(600)));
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
                calendars.linkGoogleCalendar(pending.accountId(), pending.calendarId(), code, integration);
                redirect.addFlashAttribute("googleMessage", "Your Google calendar is ready.");
            } catch (RestClientException ex) {
                redirect.addFlashAttribute("googleMessage", "Google could not confirm calendar creation. Check Google Calendar before trying again.");
            }
        }
        return calendarPage(pending.calendarId());
    }

    private String calendarPage(long calendarId) {
        return "redirect:/calendar?calendarId=" + calendarId;
    }

    private record Authorization(String state, long accountId, long calendarId, Instant expires) {}
}
