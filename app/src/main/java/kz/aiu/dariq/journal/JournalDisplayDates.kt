package kz.aiu.dariq.journal

import java.text.DateFormat
import java.util.Date

internal fun articleDate(at: Long): String = if (at > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at)) else "—"
