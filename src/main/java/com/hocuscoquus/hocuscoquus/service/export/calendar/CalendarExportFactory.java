package com.hocuscoquus.hocuscoquus.service.export.calendar;

import org.springframework.stereotype.Component;


@Component
public class CalendarExportFactory {

	/**
     * Creates an exporter for the requested format.
     *
     * @param type export format to create
     * @return exporter for {@code type}
     * @throws UnsupportedOperationException if the requested format is not implemented
     */
    public CalendarExportAbstract getCalendarExportAbstraction(CalendarExportType type) {
        return switch (type) {
            case DOWNLOAD -> new CalendarExportDownload();
        };
    }
    
    
}
