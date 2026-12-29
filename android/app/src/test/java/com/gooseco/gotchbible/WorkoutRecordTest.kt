package com.gooseco.gotchbible

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Workout history is stored as hand-written JSON; R8 renaming must not matter. */
@RunWith(AndroidJUnit4::class)
class WorkoutRecordTest {

    @Test
    fun json_roundTrip_keepsEveryField() {
        val record = WorkoutRecord(
            timestamp = 1_765_000_000_000,
            durationMillis = 1_234_567,
            clubsReps = 91,
            heartsReps = 91,
            spadesReps = 91,
            diamondsReps = 91,
            clubsExercise = "Push-up",
            heartsExercise = "Squat",
            spadesExercise = "Sit-up",
            diamondsExercise = "Burpee",
            cardCount = 26
        )

        assertEquals(record, WorkoutRecord.fromJson(record.toJson()))
    }

    @Test
    fun json_savedBeforeDeckSizes_isAFullDeck() {
        val old = """{"timestamp":1,"durationMillis":2,"clubsReps":91,"heartsReps":91,""" +
            """"spadesReps":91,"diamondsReps":91,"clubsExercise":"Push-up","heartsExercise":"Squat",""" +
            """"spadesExercise":"Sit-up","diamondsExercise":"Burpee"}"""

        assertEquals(52, WorkoutRecord.fromJson(old).cardCount)
    }
}
