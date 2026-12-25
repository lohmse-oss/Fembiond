package de.fembiond.app.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Abhaken, Lösen und erneutes Abhaken einer Einnahme bleibt in der Datenbank erhalten – auch für zurückliegende Tage. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class IntakeStorageTest {
    private lateinit var db: FembiondDatabase

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FembiondDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun close() = db.close()

    private fun phase(name: String, start: Long, end: Long?) = MedPhaseEntity(name = name, form = "oral", dose = "100 mg", schedule = "CYCLIC", dayFrom = 14, dayTo = 25, start = start, end = end, review = null, note = "")

    private suspend fun taken() = db.dao().allIntakes().filter { it.taken }.map { it.phaseId to it.day }.toSet()

    @Test
    fun tickUntickTickAgainForAPastDay() = runBlocking {
        val dao = db.dao()
        val id = dao.upsertMedPhase(phase("Progesteron", 100, null))
        dao.upsertIntake(IntakeEntity(id, 104, true))        // heute
        dao.upsertIntake(IntakeEntity(id, 103, true))        // gestern nachgetragen
        assertEquals(setOf(id to 103L, id to 104L), taken())
        dao.upsertIntake(IntakeEntity(id, 103, false))
        assertEquals(setOf(id to 104L), taken())
        dao.upsertIntake(IntakeEntity(id, 103, true))
        assertEquals(setOf(id to 103L, id to 104L), taken())
    }

    @Test
    fun ticksSurviveEditingThePhase() = runBlocking {
        val dao = db.dao()
        val id = dao.upsertMedPhase(phase("Progesteron", 100, null))
        dao.upsertIntake(IntakeEntity(id, 103, true))
        // Name, Dosis oder Ende korrigieren darf abgehakte Tage nicht löschen
        dao.upsertMedPhase(phase("Famenita", 100, 110).copy(id = id, dose = "200 mg"))
        assertEquals(setOf(id to 103L), taken())
    }

    @Test
    fun ticksSurviveMergingDuplicatePhases() = runBlocking {
        val dao = db.dao()
        val a = dao.upsertMedPhase(phase("Progesteron", 100, 109))
        val b = dao.upsertMedPhase(phase("Famenita", 110, null))
        dao.upsertIntake(IntakeEntity(a, 108, true)); dao.upsertIntake(IntakeEntity(a, 109, false))
        dao.upsertIntake(IntakeEntity(b, 109, true)); dao.upsertIntake(IntakeEntity(b, 110, true))
        dao.mergeMedPhases(phase("Famenita", 100, null).copy(id = b), listOf(a))
        assertEquals(setOf(b to 108L, b to 109L, b to 110L), taken())
        assertEquals(1, dao.allMedPhases().size)
    }

    @Test
    fun timeAndDoseAreStoredAndSurviveMerging() = runBlocking {
        val dao = db.dao()
        val a = dao.upsertMedPhase(phase("Progesteron", 100, 109))
        val b = dao.upsertMedPhase(phase("Famenita", 110, null))
        // 00:20 Uhr nach Mitternacht, zum Abend von Tag 108 gehörend, mit reduzierter Dosis
        dao.upsertIntake(IntakeEntity(a, 108, true, minute = 1460, dose = "100 mg"))
        dao.upsertIntake(IntakeEntity(b, 110, true, minute = 22 * 60))
        assertEquals(IntakeEntity(a, 108, true, 1460, "100 mg"), dao.intake(a, 108))
        dao.mergeMedPhases(phase("Famenita", 100, null).copy(id = b), listOf(a))
        assertEquals(IntakeEntity(b, 108, true, 1460, "100 mg"), dao.intake(b, 108))
        assertEquals(22 * 60, dao.intake(b, 110)!!.minute)
    }

    @Test
    fun weeklyScheduleAndSupplementFlagAreStored() = runBlocking {
        val dao = db.dao()
        val id = dao.upsertMedPhase(phase("Vitamin D", 100, null).copy(schedule = "WEEKLY", dayFrom = null, dayTo = null, weekdays = 64, supplement = true))
        val stored = dao.allMedPhases().single { it.id == id }
        assertEquals(64, stored.weekdays)
        assertEquals(true, stored.supplement)
    }

    @Test
    fun completeRangesCanBeAddedAndRemoved() = runBlocking {
        val dao = db.dao()
        val id = dao.upsertCompleteRange(CompleteRangeEntity(start = 100, end = 190))
        assertEquals(listOf(CompleteRangeEntity(id, 100, 190, "")), dao.allCompleteRanges())
        dao.deleteCompleteRange(id)
        assertEquals(emptyList<CompleteRangeEntity>(), dao.allCompleteRanges())
    }

    @Test
    fun olderBackupsWithoutTheNewFieldsStillLoad() {
        val old = """{"version":2,"periods":[],"terms":[],"synonyms":[],"entries":[],"entryTerms":[],"panics":[],"panicTerms":[],
            "meds":[{"id":1,"name":"Progesteron","form":"oral","dose":"200 mg","schedule":"CYCLIC","dayFrom":14,"dayTo":25,"start":100,"end":null,"review":null,"note":""}],
            "intakes":[{"phaseId":1,"day":105,"taken":true}],"gad":[]}"""
        val b = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(BackupData.serializer(), old)
        assertEquals(IntakeEntity(1, 105, true, null, null), b.intakes.single())
        assertEquals(0, b.meds.single().weekdays)
        assertEquals(false, b.meds.single().supplement)
        assertEquals(emptyList<CompleteRangeEntity>(), b.completeRanges)
    }
}
