package com.kimera.craft.core.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import java.util.TimeZone

/** Un calendario presente sul telefono (Google, Outlook/Exchange, Samsung, locale…). */
data class PhoneCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val accountType: String,
    val color: Int,
) {
    /** Nome del servizio, per raggruppare i calendari. */
    val provider: String
        get() {
            val t = accountType.lowercase()
            return when {
                "google" in t -> "Google"
                "outlook" in t || "exchange" in t || "microsoft" in t || t.endsWith(".eas") || "office" in t -> "Outlook / Exchange"
                "samsung" in t -> "Samsung"
                t == CalendarContract.ACCOUNT_TYPE_LOCAL.lowercase() -> "Sul telefono"
                else -> accountType.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
        }
}

/** Calendari del telefono tramite il calendario di sistema di Android (richiede i permessi del calendario). */
object PhoneCalendars {

    fun list(context: Context): List<PhoneCalendar> {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.VISIBLE,
        )
        val out = mutableListOf<PhoneCalendar>()
        context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, projection, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val access = c.getInt(5)
                val visible = c.getInt(6) == 1
                if (access < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR || !visible) continue // solo quelli in cui si può scrivere
                out += PhoneCalendar(
                    id = c.getLong(0),
                    name = c.getString(1) ?: "Calendario",
                    account = c.getString(2).orEmpty(),
                    accountType = c.getString(3).orEmpty(),
                    color = c.getInt(4),
                )
            }
        }
        return out.sortedWith(compareBy({ it.provider }, { it.account }, { it.name }))
    }

    private fun values(start: Long, end: Long, title: String, description: String) = ContentValues().apply {
        put(CalendarContract.Events.DTSTART, start)
        put(CalendarContract.Events.DTEND, end)
        put(CalendarContract.Events.TITLE, title)
        put(CalendarContract.Events.DESCRIPTION, description)
        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
    }

    /** Crea l'evento con un promemoria [reminderMinutes] prima (null = nessun promemoria). Restituisce l'id. */
    fun addEvent(context: Context, calendarId: Long, start: Long, end: Long, title: String, description: String, reminderMinutes: Int?): Long? {
        val v = values(start, end, title, description).apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.HAS_ALARM, if (reminderMinutes != null) 1 else 0)
        }
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) ?: return null
        val id = ContentUris.parseId(uri)
        if (reminderMinutes != null) {
            context.contentResolver.insert(
                CalendarContract.Reminders.CONTENT_URI,
                ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, id)
                    put(CalendarContract.Reminders.MINUTES, reminderMinutes)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                },
            )
        }
        return id
    }

    /** Aggiorna un evento creato in precedenza; false se non esiste più. */
    fun updateEvent(context: Context, eventId: Long, start: Long, end: Long, title: String, description: String): Boolean {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        return context.contentResolver.update(uri, values(start, end, title, description), null, null) > 0
    }

    fun deleteEvent(context: Context, eventId: Long) {
        runCatching {
            context.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId), null, null)
        }
    }
}
