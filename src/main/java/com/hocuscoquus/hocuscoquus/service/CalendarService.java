package com.hocuscoquus.hocuscoquus.service;

import java.net.URI;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.AccountDetails;
import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.entity.CalendarEntry;
import com.hocuscoquus.hocuscoquus.entity.Recipe;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationAbstract;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationAbstract.SyncResult;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationFactory;
import com.hocuscoquus.hocuscoquus.integration.calendar.CalendarIntegrationType;
import com.hocuscoquus.hocuscoquus.model.CalendarCreateDto;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryRecipeRequest;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryRequest;
import com.hocuscoquus.hocuscoquus.model.CalendarEntryResponse;
import com.hocuscoquus.hocuscoquus.model.CalendarScheduleRecipeRequest;
import com.hocuscoquus.hocuscoquus.service.export.calendar.CalendarExportAbstract;
import com.hocuscoquus.hocuscoquus.service.export.calendar.CalendarExportDownload;
import com.hocuscoquus.hocuscoquus.service.export.calendar.CalendarExportFactory;
import com.hocuscoquus.hocuscoquus.service.export.calendar.CalendarExportType;

@Service
public class CalendarService {
    private static final int MAX_CALENDAR_TEXT_LENGTH = 255;
    private final CalendarIntegrationFactory integrationFactory;
    private final CalendarExportFactory calendarExportFactory;

    @PersistenceContext
    private EntityManager entityManager;

    public CalendarService(CalendarIntegrationFactory integrationFactory, CalendarExportFactory calendarExportFactory) {
        this.integrationFactory = integrationFactory;
        this.calendarExportFactory = calendarExportFactory;
    }

    @Transactional
    public Calendar createCalendar(
            CalendarCreateDto calendarCreateDto,
            long accountId) {
        String name = calendarCreateDto.getCalendarName();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("A calendar name is required.");
        }
        name = name.trim();
        if (name.length() > MAX_CALENDAR_TEXT_LENGTH) {
            throw new IllegalArgumentException("A calendar name cannot exceed 255 characters.");
        }

        String description = calendarCreateDto.getDescription();
        if (description != null) {
            description = description.trim();
            if (description.length() > MAX_CALENDAR_TEXT_LENGTH) {
                throw new IllegalArgumentException("A calendar description cannot exceed 255 characters.");
            }
        }

        Account account = entityManager.find(Account.class, accountId);
        if (account == null) {
            throw new IllegalArgumentException("Account not found for ID: " + accountId);
        }

        Calendar calendar = new Calendar();
        calendar.setCalendarName(name);
        calendar.setDescription(description == null || description.isBlank() ? null : description);
        calendar.setAccount(account);
        entityManager.persist(calendar);
        return calendar;
    }

    @Transactional(readOnly = true)
    public Calendar getCalendarForAccount(long calendarId, long accountId) {
        return entityManager.createQuery("""
                SELECT c FROM Calendar c
                WHERE c.calendarId = :calendarId
                AND c.account.accountId = :accountId
                """, Calendar.class)
                .setParameter("calendarId", calendarId)
                .setParameter("accountId", accountId)
                .getResultList()
                .stream()
                .findFirst()
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<Calendar> getCalendarsForAccount(long accountId) {
        return entityManager.createQuery("""
                SELECT c FROM Calendar c
                WHERE c.account.accountId = :accountId
                """, Calendar.class)
                .setParameter("accountId", accountId)
                .getResultList();
    }

    @Transactional
    public boolean deleteCalendar(long requesterId, long calendarId) {
        Calendar calendar = entityManager.find(Calendar.class, calendarId);

        if (calendar == null) {
            throw new IllegalArgumentException(
                    "Calendar not found for ID: " + calendarId);
        }

        if (calendar.getAccountId() != requesterId) {
            throw new IllegalArgumentException(
                    "Account with ID " + requesterId
                    + " attempting to delete calendar from account with ID "
                    + calendar.getAccountId());
        }

        for (CalendarEntry entry : new ArrayList<>(calendar.getEntries())) {
            removeCalendarEntry(entry);
        }

        entityManager.remove(calendar);

        return true;
    }

    @Transactional
    public CalendarEntryResponse addEntry(
            long accountId,
            long calendarId,
            CalendarEntryRequest request) {

        if (request == null || request.dateTime() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Date and time are required");
        }
        Date dateTime = Date.from(request.dateTime());

        Calendar calendar = requireOwnedCalendarForUpdate(accountId, calendarId);

        if (calendar.getEntries().stream().anyMatch(
                e -> e.getDateTime().getTime() == dateTime.getTime())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A calendar entry already exists at this date and time");
        }

        CalendarEntry entry = new CalendarEntry();
        entry.setCalendar(calendar);
        entry.setDateTime(dateTime);
        entityManager.persist(entry);
        calendar.getEntries().add(entry);

        return CalendarEntryResponse.fromEntity(entry);
    }

    @Transactional(readOnly = true)
    public List<CalendarEntryResponse> getEntries(
            long accountId, long calendarId) {

        if (getCalendarForAccount(calendarId, accountId) == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Calendar not found");
        }

        return entityManager.createQuery("""
                SELECT e FROM CalendarEntry e
                WHERE e.calendar.calendarId = :calendarId
                ORDER BY e.dateTime ASC, e.calendarEntryId ASC
                """, CalendarEntry.class)
                .setParameter("calendarId", calendarId)
                .getResultList()
                .stream()
                .map(CalendarEntryResponse::fromEntity)
                .toList();
    }

    @Transactional
    public void deleteEntry(
            long accountId,
            long calendarId,
            long calendarEntryId) {

        requireOwnedCalendarForUpdate(accountId, calendarId);

        CalendarEntry entry = requireCalendarEntry(
                calendarId, calendarEntryId);

        removeCalendarEntry(entry);
    }

    @Transactional
    public CalendarEntryResponse updateEntry(
            long accountId,
            long calendarId,
            long calendarEntryId,
            CalendarEntryRequest request) {

        if (request == null || request.dateTime() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Date and time are required");
        }
        Date dateTime = Date.from(request.dateTime());

        Calendar calendar = requireOwnedCalendarForUpdate(accountId, calendarId);
        CalendarEntry entry = requireCalendarEntry(calendarId, calendarEntryId);

        if (calendar.getEntries().stream().anyMatch(e ->
                e.getCalendarEntryId() != calendarEntryId
                && e.getDateTime().getTime() == dateTime.getTime())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "A calendar entry already exists at this date and time");
        }

        entry.setDateTime(dateTime);
        return CalendarEntryResponse.fromEntity(entry);
    }

    @Transactional
    public CalendarEntryResponse addRecipe(
            long accountId,
            long calendarId,
            long calendarEntryId,
            CalendarEntryRecipeRequest request) {

        if (request == null || request.recipeId() == null || request.recipeId() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid recipe ID");
        }

        requireOwnedCalendarForUpdate(accountId, calendarId);
        CalendarEntry entry = requireCalendarEntry(calendarId, calendarEntryId);

        Recipe recipe = entityManager.find(Recipe.class, request.recipeId());
        if (recipe == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found");
        }

        if (entry.getRecipes().stream().anyMatch(
                r -> r.getRecipeId() == recipe.getRecipeId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Recipe is already scheduled for this date and time");
        }

        entry.getRecipes().add(recipe);
        return CalendarEntryResponse.fromEntity(entry);
    }

    @Transactional
    public void removeRecipe(
            long accountId,
            long calendarId,
            long calendarEntryId,
            long recipeId) {

        requireOwnedCalendarForUpdate(accountId, calendarId);
        CalendarEntry entry = requireCalendarEntry(calendarId, calendarEntryId);

        if (!entry.getRecipes().removeIf(recipe -> recipe.getRecipeId() == recipeId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Recipe not found in calendar entry");
        }

        if (entry.getRecipes().isEmpty()) {
            removeCalendarEntry(entry);
        }
    }

    @Transactional
    public CalendarEntryResponse scheduleRecipe(
            long accountId,
            long calendarId,
            CalendarScheduleRecipeRequest request) {

        if (request == null || request.dateTime() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Date and time are required");
        }
        if (request.recipeId() == null || request.recipeId() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid recipe ID");
        }
        Date dateTime = Date.from(request.dateTime());

        Calendar calendar = requireOwnedCalendarForUpdate(accountId, calendarId);

        Recipe recipe = entityManager.find(Recipe.class, request.recipeId());
        if (recipe == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found");
        }

        CalendarEntry entry = calendar.getEntries().stream()
                .filter(e -> e.getDateTime().getTime() == dateTime.getTime())
                .findFirst()
                .orElse(null);

        if (entry == null) {
            entry = new CalendarEntry();
            entry.setCalendar(calendar);
            entry.setDateTime(dateTime);
            entityManager.persist(entry);
            calendar.getEntries().add(entry);
        }

        if (entry.getRecipes().stream().anyMatch(
                r -> r.getRecipeId() == recipe.getRecipeId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Recipe is already scheduled for this date and time");
        }

        entry.getRecipes().add(recipe);
        return CalendarEntryResponse.fromEntity(entry);
    }


    private CalendarIntegrationAbstract googleCalendar() {
        return integrationFactory.getIntegration(CalendarIntegrationType.GOOGLE);
    }

    public URI getGoogleAuthorizationUrl(String state) {
        return googleCalendar().authorize(state);
    }

    public String exchangeGoogleAuthorizationCode(String code) {
        return googleCalendar().exchangeCode(code);
    }

    @Transactional
    public void linkGoogleCalendar(long accountId, long calendarId, String accessToken) {
        Calendar calendar = requireOwnedCalendarForUpdate(accountId, calendarId);
        if (calendar.getGoogleCalendarId() == null) {
            calendar.setGoogleCalendarId(googleCalendar().connect(accessToken, calendar.getCalendarName()));
        }
    }

    @Transactional
    public SyncResult syncGoogleCalendar(long accountId, long calendarId, String accessToken) {
        Calendar calendar = requireOwnedCalendarForUpdate(accountId, calendarId);
        if (calendar.getGoogleCalendarId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Create the Google calendar first.");
        }
        var entries = calendar.getEntries().stream().map(CalendarEntryResponse::fromEntity).toList();
        return googleCalendar().sync(accessToken, calendar.getGoogleCalendarId(), calendarId, entries);
    }

    private void removeCalendarEntry(CalendarEntry entry) {
        entry.getRecipes().clear();
        entry.getCalendar().getEntries().remove(entry);
        entityManager.remove(entry);
    }

    private Calendar requireOwnedCalendarForUpdate(
            long accountId, long calendarId) {

        Calendar calendar = entityManager.find(
                Calendar.class,
                calendarId,
                LockModeType.PESSIMISTIC_WRITE);

        if (calendar == null
                || calendar.getAccount() == null
                || calendar.getAccountId() != accountId) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Calendar not found");
        }

        return calendar;
    }

    private CalendarEntry requireCalendarEntry(
            long calendarId, long calendarEntryId) {

        CalendarEntry entry = entityManager.find(
                CalendarEntry.class, calendarEntryId);

        if (entry == null
                || entry.getCalendar().getCalendarId() != calendarId) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Calendar entry not found");
        }

        return entry;
    }

	public ResponseEntity<?> processCalendarDownload(AccountDetails details, long calendarId) {
		
		Calendar calendar = getCalendarForAccount(calendarId, details.getAccountId());
		if (calendar == null) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Calendar not found");
		}
		
		byte[] file = downloadCalendar(calendar);

		String filename = String.join("_", calendar.getCalendarName().split(" ")) + ".ics";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment", filename);
        headers.setContentLength(file.length);

        return ResponseEntity.ok()
                .headers(headers)
                .body(file);
	}
	
	public byte[] downloadCalendar(Calendar calendar) {
		
		CalendarExportAbstract exporter = calendarExportFactory.getCalendarExportAbstraction(CalendarExportType.DOWNLOAD);

		if (!(exporter instanceof CalendarExportDownload downloadExporter)) {
            throw new IllegalStateException("Calendar download export failed");
        }
    	
    	if (!downloadExporter.export(calendar)) {
            throw new IllegalStateException("Calendar download export failed");
        }
    	
    	return downloadExporter.getFile();
	}
}
