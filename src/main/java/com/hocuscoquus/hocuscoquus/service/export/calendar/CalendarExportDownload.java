package com.hocuscoquus.hocuscoquus.service.export.calendar;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

import com.hocuscoquus.hocuscoquus.entity.Calendar;
import com.hocuscoquus.hocuscoquus.entity.CalendarEntry;

public class CalendarExportDownload extends CalendarExportAbstract {

	private static final String CRLF = "\r\n";
	private static final String UID_DOMAIN = "hocuscoquus.com"; // change to your domain
	private static final Duration DEFAULT_EVENT_LENGTH = Duration.ofHours(1);
	private static final DateTimeFormatter ICS_UTC = DateTimeFormatter
			.ofPattern("yyyyMMdd'T'HHmmss'Z'")
			.withZone(ZoneOffset.UTC);

	private byte[] file;
	
	
	public CalendarExportDownload() {
		
	}
	
	
	@Override
	public boolean export(Calendar calendar) {
			file = generateIcs(calendar);
			return true;		
	}
	
	
	private byte[] generateIcs(Calendar calendar) {
		StringBuilder out = new StringBuilder();
		String stamp = ICS_UTC.format(Instant.now());

		appendLine(out, "BEGIN:VCALENDAR");
		appendLine(out, "VERSION:2.0");
		appendLine(out, "PRODID:-//HocusCoquus//Calendar Export//EN");
		appendLine(out, "CALSCALE:GREGORIAN");
		appendLine(out, "METHOD:PUBLISH");
		appendLine(out, "X-WR-CALNAME:" + escape(calendar.getCalendarName()));
		if (calendar.getDescription() != null && !calendar.getDescription().isBlank()) {
			appendLine(out, "X-WR-CALDESC:" + escape(calendar.getDescription()));
		}

		for (CalendarEntry entry : calendar.getEntries()) {
			Instant start = Instant.ofEpochMilli(entry.getDateTime().getTime()); // safe for java.sql.* subclasses
			Instant end = start.plus(DEFAULT_EVENT_LENGTH);

			List<String> recipeNames = entry.getRecipes().stream()
					.map(r -> r.getRecipeName()) // adjust to your Recipe getter
					.collect(Collectors.toList());

			String summary = recipeNames.isEmpty()
					? calendar.getCalendarName()
					: String.join(", ", recipeNames);
			String description = recipeNames.isEmpty()
					? ""
					: "Recipes:\n" + recipeNames.stream().map(n -> "- " + n).collect(Collectors.joining("\n"));

			appendLine(out, "BEGIN:VEVENT");
			appendLine(out, "UID:entry-" + entry.getCalendarEntryId() + "@" + UID_DOMAIN);
			appendLine(out, "DTSTAMP:" + stamp);
			appendLine(out, "DTSTART:" + ICS_UTC.format(start));
			appendLine(out, "DTEND:" + ICS_UTC.format(end));
			appendLine(out, "SUMMARY:" + escape(summary));
			if (!description.isEmpty()) {
				appendLine(out, "DESCRIPTION:" + escape(description));
			}
			appendLine(out, "END:VEVENT");
		}

		appendLine(out, "END:VCALENDAR");
		return out.toString().getBytes(StandardCharsets.UTF_8);
	}


	/** Escapes TEXT values per RFC 5545 section 3.3.11. */
	private static String escape(String text) {
		if (text == null) return "";
		return text.replace("\\", "\\\\")
				.replace(";", "\\;")
				.replace(",", "\\,")
				.replace("\r\n", "\\n")
				.replace("\n", "\\n")
				.replace("\r", "\\n");
	}


	/** Appends a content line, folded at 75 octets without splitting multi-byte characters. */
	private static void appendLine(StringBuilder out, String line) {
		int octets = 0;
		for (int i = 0; i < line.length(); ) {
			int cp = line.codePointAt(i);
			int size = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
			if (octets + size > 75) {
				out.append(CRLF).append(' ');
				octets = 1; // the leading space counts toward the limit
			}
			out.appendCodePoint(cp);
			octets += size;
			i += Character.charCount(cp);
		}
		out.append(CRLF);
	}
	
	
	public byte[] getFile() {
		return file;
	}
}