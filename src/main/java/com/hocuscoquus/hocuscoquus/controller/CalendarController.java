package com.hocuscoquus.hocuscoquus.controller;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.ModelAndView;

import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.model.CalendarCreateDto;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryRecipeRequest;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryRequest;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse;
import com.hocuscoquus.hocuscoquus.model.CalendarScheduleRecipeRequest;
import com.hocuscoquus.hocuscoquus.service.CalendarService;

import jakarta.validation.Valid;

@RestController
public class CalendarController {
    private final CalendarService calendarService;

    public CalendarController(CalendarService calendarService) {
        this.calendarService = calendarService;
    }

    @GetMapping("/calendar")
    public ModelAndView calendar(
            @AuthenticationPrincipal AccountDetails details,
            @RequestParam(required = false) Long calendarId,
            Model model) {

        Calendar currentCalendar;

        if (calendarId != null) {
            currentCalendar = calendarService.getCalendarForAccount(
                    calendarId, details.getAccountId());
        } else {
            currentCalendar = calendarService.getCalendarsForAccount(
                    details.getAccountId())
                    .stream()
                    .min(Comparator.comparingLong(Calendar::getCalendarId))
                    .orElse(null);
        }

        model.addAttribute("currentCalendar", currentCalendar);

        return new ModelAndView("calendar", model.asMap());
    }

    @GetMapping("/calendar/switch")
    public ModelAndView switchCalendarPage(
            @AuthenticationPrincipal AccountDetails details,
            Model model) {
        model.addAttribute("calendars", calendarService.getCalendarsForAccount(details.getAccountId()));
        return new ModelAndView("calendar-switch", model.asMap());
    }

    @PostMapping("/api/calendar/switch")
    public ModelAndView switchCalendar(
            @AuthenticationPrincipal AccountDetails details,
            @RequestParam long calendarId,
            Model model) {
        if (calendarService.getCalendarForAccount(calendarId, details.getAccountId()) == null) {
            model.addAttribute("calendarSwitchError", "Calendar not found.");
            model.addAttribute("calendars", calendarService.getCalendarsForAccount(details.getAccountId()));
            return new ModelAndView("calendar-switch", model.asMap());
        }
        return new ModelAndView("redirect:/calendar?calendarId=" + calendarId);
    }

    @DeleteMapping("/api/calendars/{calendarId}")
    public void deleteCalendar(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId) {
        calendarService.deleteCalendar(details.getAccountId(), calendarId);
    }

    @PostMapping(path = "/api/calendar/create", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, ?>> createCalendar(
            @AuthenticationPrincipal AccountDetails details,
            @RequestBody CalendarCreateDto request) {
        try {
            long calendarId = calendarService.createCalendar(request, details.getAccountId()).getCalendarId();
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("calendarId", calendarId));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/api/calendar")
    public ResponseEntity<List<Map<String, Object>>> getCalendars(
            @AuthenticationPrincipal AccountDetails details) {

        return ResponseEntity.ok(
                calendarService.getCalendarsForAccount(
                        details.getAccountId())
                        .stream()
                        .map(calendar -> Map.<String, Object>of(
                                "calendarId", calendar.getCalendarId(),
                                "calendarName", calendar.getCalendarName()))
                        .toList());
    }

    @GetMapping("/api/calendar/{calendarId}/entries")
    public ResponseEntity<List<CalendarEntryResponse>> getEntries(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId) {

        return ResponseEntity.ok(
                calendarService.getEntries(
                        details.getAccountId(), calendarId));
    }

    @PostMapping("/api/calendar/{calendarId}/entries/create")
    public ResponseEntity<CalendarEntryResponse> addEntry(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId,
            @Valid @RequestBody CalendarEntryRequest request) {

        CalendarEntryResponse response = calendarService.addEntry(
                details.getAccountId(), calendarId, request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PutMapping("/api/calendar/{calendarId}/entries/update/{calendarEntryId}")
    public ResponseEntity<CalendarEntryResponse> updateEntry(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId,
            @PathVariable long calendarEntryId,
            @Valid @RequestBody CalendarEntryRequest request) {

        return ResponseEntity.ok(
                calendarService.updateEntry(
                        details.getAccountId(),
                        calendarId,
                        calendarEntryId,
                        request));
    }

    @DeleteMapping("/api/calendar/{calendarId}/entries/delete/{calendarEntryId}")
    public ResponseEntity<Void> deleteEntry(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId,
            @PathVariable long calendarEntryId) {

        calendarService.deleteEntry(
                details.getAccountId(),
                calendarId,
                calendarEntryId);

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/calendar/{calendarId}/entries/{calendarEntryId}/recipes/add")
    public ResponseEntity<CalendarEntryResponse> addRecipe(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId,
            @PathVariable long calendarEntryId,
            @Valid @RequestBody CalendarEntryRecipeRequest request) {

        return ResponseEntity.ok(
                calendarService.addRecipe(
                        details.getAccountId(),
                        calendarId,
                        calendarEntryId,
                        request));
    }

    @DeleteMapping("/api/calendar/{calendarId}/entries/{calendarEntryId}/recipes/remove/{recipeId}")
    public ResponseEntity<Void> removeRecipe(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId,
            @PathVariable long calendarEntryId,
            @PathVariable long recipeId) {

        calendarService.removeRecipe(
                details.getAccountId(),
                calendarId,
                calendarEntryId,
                recipeId);

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/calendar/{calendarId}/recipes/schedule")
    public ResponseEntity<CalendarEntryResponse> scheduleRecipe(
            @AuthenticationPrincipal AccountDetails details,
            @PathVariable long calendarId,
            @Valid @RequestBody CalendarScheduleRecipeRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED).body(
                calendarService.scheduleRecipe(
                        details.getAccountId(),
                        calendarId,
                        request));
    }
    
    @GetMapping("/api/calendar/{calendarId}/download")
    public ResponseEntity<?> downloadCalendar( @AuthenticationPrincipal AccountDetails details, @PathVariable long calendarId ) {
    	return calendarService.processCalendarDownload(details, calendarId);
    }
}
