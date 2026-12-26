package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EcutDao {
    // Courses (active rows only; soft-deleted tombstones excluded)
    @Query(
        "SELECT * FROM courses " +
            "WHERE year = :year AND term = :term AND deletedAtMillis IS NULL " +
            "ORDER BY CASE WHEN day IS NULL THEN 99 ELSE day END ASC, id ASC"
    )
    fun getCoursesForSemester(year: Int, term: Int): Flow<List<CourseEntity>>

    @Query(
        "SELECT * FROM courses " +
            "WHERE year = :year AND term = :term AND deletedAtMillis IS NULL " +
            "ORDER BY CASE WHEN day IS NULL THEN 99 ELSE day END ASC, id ASC"
    )
    suspend fun getCoursesForSemesterSync(year: Int, term: Int): List<CourseEntity>

    @Query("SELECT * FROM courses ORDER BY year ASC, term ASC, id ASC")
    suspend fun getAllCoursesIncludingDeleted(): List<CourseEntity>

    @Query("SELECT COUNT(*) FROM courses WHERE deletedAtMillis IS NULL")
    suspend fun getCourseCount(): Int

    @Query("DELETE FROM courses WHERE year = :year AND term = :term AND isManual = 0")
    suspend fun deleteSyncedCoursesForSemester(year: Int, term: Int)

    @Query("DELETE FROM courses WHERE year = :year AND term = :term")
    suspend fun deleteCoursesForSemester(year: Int, term: Int)

    @Query("UPDATE courses SET deletedAtMillis = :now, updatedAtMillis = :now, updatedByDeviceId = :deviceId WHERE year = :year AND term = :term AND isManual = 1 AND deletedAtMillis IS NULL")
    suspend fun softDeleteManualCoursesForSemester(year: Int, term: Int, now: Long, deviceId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourses(courses: List<CourseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourse(course: CourseEntity)

    @Update
    suspend fun updateCourse(course: CourseEntity)

    @Query("UPDATE courses SET deletedAtMillis = :now, updatedAtMillis = :now, updatedByDeviceId = :deviceId WHERE id = :id")
    suspend fun softDeleteCourseById(id: Long, now: Long, deviceId: String)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun deleteCourseById(id: Long)

    // Course Reminders (Homework / Teacher Tasks)
    @Query("SELECT * FROM course_reminders WHERE deletedAtMillis IS NULL ORDER BY isDone ASC, triggerAtMillis ASC")
    fun getAllReminders(): Flow<List<CourseReminderEntity>>

    @Query("SELECT * FROM course_reminders ORDER BY updatedAtMillis ASC, id ASC")
    suspend fun getAllRemindersIncludingDeleted(): List<CourseReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: CourseReminderEntity): Long

    @Update
    suspend fun updateReminder(reminder: CourseReminderEntity)

    @Query("UPDATE course_reminders SET isDone = :isDone, updatedAtMillis = :now, updatedByDeviceId = :deviceId WHERE id = :id")
    suspend fun updateReminderDone(id: Long, isDone: Boolean, now: Long, deviceId: String)

    @Query("UPDATE course_reminders SET deletedAtMillis = :now, updatedAtMillis = :now, updatedByDeviceId = :deviceId WHERE id = :id")
    suspend fun softDeleteReminderById(id: Long, now: Long, deviceId: String)

    @Query("DELETE FROM courses WHERE deletedAtMillis IS NOT NULL AND deletedAtMillis < :cutoffMillis")
    suspend fun purgeExpiredCourseTombstones(cutoffMillis: Long): Int

    @Query("DELETE FROM course_reminders WHERE deletedAtMillis IS NOT NULL AND deletedAtMillis < :cutoffMillis")
    suspend fun purgeExpiredReminderTombstones(cutoffMillis: Long): Int

    @Query("DELETE FROM course_reminders WHERE id = :id")
    suspend fun deleteReminderById(id: Long)

    @Query("DELETE FROM courses WHERE isManual = 1")
    suspend fun deleteAllManualCourses()

    @Query("DELETE FROM courses WHERE isManual = 0")
    suspend fun deleteAllOfficialCourses()

    @Query("DELETE FROM course_reminders")
    suspend fun deleteAllReminders()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminders(reminders: List<CourseReminderEntity>)

    @Query("SELECT * FROM courses WHERE year = :year AND term = :term AND isManual = 0")
    suspend fun getOfficialCoursesForSemesterSync(year: Int, term: Int): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE isManual = 1")
    suspend fun getAllManualCoursesSync(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE isManual = 0")
    suspend fun getAllOfficialCoursesSync(): List<CourseEntity>

    @Update
    suspend fun updateCourses(courses: List<CourseEntity>)

    @Query("DELETE FROM courses WHERE id IN (:ids)")
    suspend fun deleteCoursesByIds(ids: List<Long>)

    @Update
    suspend fun updateReminders(reminders: List<CourseReminderEntity>)

    @Query("DELETE FROM course_reminders WHERE id IN (:ids)")
    suspend fun deleteRemindersByIds(ids: List<Long>)

    @Update
    suspend fun updateGrades(grades: List<GradeEntity>)

    @Query("DELETE FROM grades WHERE id IN (:ids)")
    suspend fun deleteGradesByIds(ids: List<Long>)

    @Transaction
    suspend fun applyCoursesDiffAtomically(
        toInsert: List<CourseEntity>,
        toUpdate: List<CourseEntity>,
        toDeleteIds: List<Long>
    ) {
        if (toDeleteIds.isNotEmpty()) {
            toDeleteIds.chunked(500).forEach { deleteCoursesByIds(it) }
        }
        if (toUpdate.isNotEmpty()) {
            updateCourses(toUpdate)
        }
        if (toInsert.isNotEmpty()) {
            insertCourses(toInsert)
        }
    }

    @Transaction
    suspend fun applyRemindersDiffAtomically(
        toInsert: List<CourseReminderEntity>,
        toUpdate: List<CourseReminderEntity>,
        toDeleteIds: List<Long>
    ) {
        if (toDeleteIds.isNotEmpty()) {
            toDeleteIds.chunked(500).forEach { deleteRemindersByIds(it) }
        }
        if (toUpdate.isNotEmpty()) {
            updateReminders(toUpdate)
        }
        if (toInsert.isNotEmpty()) {
            insertReminders(toInsert)
        }
    }

    @Transaction
    suspend fun applyGradesDiffAtomically(
        toInsert: List<GradeEntity>,
        toUpdate: List<GradeEntity>,
        toDeleteIds: List<Long>
    ) {
        if (toDeleteIds.isNotEmpty()) {
            toDeleteIds.chunked(500).forEach { deleteGradesByIds(it) }
        }
        if (toUpdate.isNotEmpty()) {
            updateGrades(toUpdate)
        }
        if (toInsert.isNotEmpty()) {
            insertGrades(toInsert)
        }
    }

    @Transaction
    suspend fun applyEduSnapshotDiffAtomically(
        coursesInsert: List<CourseEntity>,
        coursesUpdate: List<CourseEntity>,
        coursesDeleteIds: List<Long>,
        gradesInsert: List<GradeEntity>,
        gradesUpdate: List<GradeEntity>,
        gradesDeleteIds: List<Long>
    ) {
        applyCoursesDiffAtomically(coursesInsert, coursesUpdate, coursesDeleteIds)
        applyGradesDiffAtomically(gradesInsert, gradesUpdate, gradesDeleteIds)
    }

    // Grades
    @Query("SELECT * FROM grades ORDER BY semSort ASC, id ASC")
    fun getAllGrades(): Flow<List<GradeEntity>>

    @Query("SELECT * FROM grades ORDER BY semSort ASC, id ASC")
    suspend fun getAllGradesSync(): List<GradeEntity>

    @Query("SELECT COUNT(*) FROM grades")
    suspend fun getGradeCount(): Int

    @Query("DELETE FROM grades")
    suspend fun deleteAllGrades()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrades(grades: List<GradeEntity>)

    // Grab Targets
    @Query("SELECT * FROM grab_targets ORDER BY priority ASC, id ASC")
    fun getAllGrabTargets(): Flow<List<GrabTargetEntity>>

    @Query("SELECT COUNT(*) FROM grab_targets")
    suspend fun getGrabTargetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrabTarget(target: GrabTargetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrabTargets(targets: List<GrabTargetEntity>)

    @Query("UPDATE grab_targets SET status = :status WHERE id = :id")
    suspend fun updateGrabTargetStatus(id: Long, status: String)

    @Query("UPDATE grab_targets SET status = 'PENDING'")
    suspend fun resetAllGrabTargetStatuses()

    @Query("DELETE FROM grab_targets WHERE id = :id")
    suspend fun deleteGrabTargetById(id: Long)
}
