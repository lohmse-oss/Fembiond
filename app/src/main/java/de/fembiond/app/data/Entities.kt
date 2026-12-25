package de.fembiond.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "periods", indices = [Index(value = ["start"], unique = true)])
data class PeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val start: Long,
    val end: Long?,
    val approximate: Boolean,
    val backfilled: Boolean,
)

@Serializable
@Entity(tableName = "terms", indices = [Index(value = ["label", "category"], unique = true)])
data class TermEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val category: String,
    val valence: Int?,
    val builtIn: Boolean,
    val useCount: Int = 0,
    val lastUsed: Long? = null,
    val hidden: Boolean = false,
)

@Serializable
@Entity(tableName = "synonyms")
data class SynonymEntity(
    @PrimaryKey val phrase: String,
    val termId: Long,
)

@Serializable
@Entity(tableName = "entries", indices = [Index("day")])
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val minute: Int,
    val note: String,
    val source: String,
    val backfilled: Boolean,
)

@Serializable
@Entity(
    tableName = "entry_terms",
    foreignKeys = [
        ForeignKey(EntryEntity::class, ["id"], ["entryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TermEntity::class, ["id"], ["termId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("entryId"), Index("termId")],
)
data class EntryTermEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long,
    val termId: Long,
    val intensity: Int?,
    val valence: Int?,
)

@Serializable
@Entity(tableName = "panics", indices = [Index("day")])
data class PanicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val minute: Int,
    val durationMinutes: Int?,
    val intensity: Int,
    val note: String,
    val backfilled: Boolean,
    /** Unruhe-Stufe 1–5 (5 = Panikattacke). Ältere Einträge waren Panikattacken. */
    @ColumnInfo(defaultValue = "5") val level: Int = 5,
    val eventId: Long? = null,
)

@Serializable
@Entity(tableName = "events", indices = [Index("day")])
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val type: String,
    val title: String,
    val note: String,
    val outcome: String,
)

@Serializable
@Entity(
    tableName = "panic_terms",
    primaryKeys = ["panicId", "termId"],
    foreignKeys = [
        ForeignKey(PanicEntity::class, ["id"], ["panicId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TermEntity::class, ["id"], ["termId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("termId")],
)
data class PanicTermEntity(val panicId: Long, val termId: Long)

@Serializable
@Entity(tableName = "med_phases")
data class MedPhaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val form: String,
    val dose: String,
    val schedule: String,
    val dayFrom: Int?,
    val dayTo: Int?,
    val start: Long,
    val end: Long?,
    val review: Long?,
    val note: String,
    /** Wochentage bei wöchentlichem Schema als Bitmaske (Montag = 1, Dienstag = 2, … Sonntag = 64). */
    @ColumnInfo(defaultValue = "0") val weekdays: Int = 0,
    /** Ergänzungsmittel (z. B. Vitamin D): Einnahme wird geführt, der Zyklus gilt dadurch nicht als „unter Medikation“. */
    @ColumnInfo(defaultValue = "0") val supplement: Boolean = false,
)

@Serializable
@Entity(
    tableName = "intakes",
    primaryKeys = ["phaseId", "day"],
    foreignKeys = [ForeignKey(MedPhaseEntity::class, ["id"], ["phaseId"], onDelete = ForeignKey.CASCADE)],
)
data class IntakeEntity(
    val phaseId: Long,
    /** Tag, zu dem die Einnahme laut Schema gehört. */
    val day: Long,
    val taken: Boolean,
    /** Uhrzeit der Einnahme in Minuten ab Mitternacht dieses Tages; ab 1440 = nach Mitternacht (Folgetag). Null = unbekannt. */
    val minute: Int? = null,
    /** Abweichende Dosis an diesem Tag; null = Dosis der Phase. */
    val dose: String? = null,
)

/**
 * Zeitraum, in dem jede Unruhe eingetragen wurde – Tage ohne Eintrag gelten darin als ruhig.
 * Macht nachgetragene Monate mit täglich erfassten vergleichbar.
 */
@Serializable
@Entity(tableName = "complete_ranges")
data class CompleteRangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val start: Long,
    val end: Long,
    val note: String = "",
)

@Serializable
@Entity(tableName = "gad")
data class GadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val answers: String,
    val score: Int,
)

/** Zeile für die Statistik: Begriff eines Eintrags mit Zeitpunkt. */
data class OccurrenceRow(
    val entryId: Long,
    val day: Long,
    val minute: Int,
    val label: String,
    val category: String,
    val intensity: Int?,
    val valence: Int?,
    val backfilled: Boolean,
    val note: String,
)

data class PanicTermRow(val panicId: Long, val label: String, val category: String)

/** Menopause Rating Scale: 11 Antworten 0–4. */
@Serializable
@Entity(tableName = "mrs")
data class MrsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val answers: String,
    val total: Int,
)

/** Persönliche Angaben – nur lokal und verschlüsselt gespeichert. */
@Serializable
@Entity(tableName = "profile")
data class ProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String,
    val birthDate: Long?,
)
