package com.hocuscoquus.hocuscoquus;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.hocuscoquus.hocuscoquus.entity.Account;
import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.model.CalendarCreateDto;
import com.hocuscoquus.hocuscoquus.service.AccountService;
import com.hocuscoquus.hocuscoquus.service.CalendarService;

@SpringBootTest
@Transactional
public class DeleteCalendarTest {
    @Autowired
    CalendarService calendarService;

    @Autowired
    AccountService accountService;

    private Account createAccount() {
        return accountService.createAccount(
                "Test", "test" + UUID.randomUUID() + "@test.com", "password");
    }

    private Calendar createCalendar(Account account) {
        CalendarCreateDto dto = new CalendarCreateDto();
        dto.setCalendarName("Test Calendar");
        dto.setDescription("Test description");
        return calendarService.createCalendar(dto, account.getAccountId());
    }

    @Test
    void testingCalendarNotFound() {
        // Create account with no calendar and a non-existent calendar id
        Account account = createAccount();
        long missingCalendarId = -999;

        // Non-existent calendar should not be found
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> calendarService.deleteCalendar(account.getAccountId(), missingCalendarId));
        assertTrue(ex.getMessage().contains("Calendar not found"));
    }

    @Test
    void testingCalendarNotOwnedByRequester() {
        // Create two different accounts for calender owner and delete requester
        Account owner = createAccount();
        Account requester = createAccount();
        Calendar calendar = createCalendar(owner);
        long calendarId = calendar.getCalendarId();

        // Calendar should not be deleted by requester with a different account
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> calendarService.deleteCalendar(requester.getAccountId(), calendarId));
        assertTrue(ex.getMessage().contains("attempting to delete calendar"));

        // Calendar should still exist
        Calendar after = calendarService.getCalendarForAccount(calendarId, owner.getAccountId());
        assertNotNull(after);
    }

    @Test
    void testingValidRequest() {
        // Create account with a calendar
        Account account = createAccount();
        Calendar calendar = createCalendar(account);
        long calendarId = calendar.getCalendarId();

        // Confirm calendar exists
        assertNotNull(calendarService.getCalendarForAccount(calendarId, account.getAccountId()));

        // Delete calendar
        assertTrue(calendarService.deleteCalendar(account.getAccountId(), calendarId));

        // Calendar should not exist
        assertNull(calendarService.getCalendarForAccount(calendarId, account.getAccountId()));
        assertTrue(calendarService.getCalendarsForAccount(account.getAccountId()).isEmpty());
    }
}
