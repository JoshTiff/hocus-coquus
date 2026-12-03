package com.hocuscoquus.hocuscoquus.service.export.calendar;

import com.hocuscoquus.hocuscoquus.entity.Calendar;

public abstract class CalendarExportAbstract {

	/**
     * Exports the given calendar in the format provided by an implementation.
     *
     * @param calendar calendar to export
     * @return {@code true} if the export succeeds; otherwise {@code false}
     */
    public abstract boolean export(Calendar calendar);
    
}
