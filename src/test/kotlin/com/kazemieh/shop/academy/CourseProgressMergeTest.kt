package com.kazemieh.shop.academy

import com.kazemieh.shop.academy.api.dto.UpdateProgressRequest
import com.kazemieh.shop.academy.application.CourseService
import com.kazemieh.shop.academy.persistence.*
import com.kazemieh.shop.academy.persistence.entity.*
import com.kazemieh.shop.shared.error.ForbiddenException
import io.mockk.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.Optional

class CourseProgressMergeTest {
    private val lessons = mockk<LessonRepository>()
    private val courses = mockk<CourseRepository>()
    private val enrollments = mockk<EnrollmentRepository>()
    private val records = mockk<LessonProgressRepository>()
    private val service = CourseService(courses, lessons, enrollments, records, mockk(), mockk())

    init {
        val lesson = mockk<LessonEntity>()
        val course = mockk<CourseEntity>()
        every { lesson.section.course.id } returns 7L
        every { lessons.findById(3) } returns Optional.of(lesson)
        every { course.sections } returns mutableListOf()
        every { courses.findById(7) } returns Optional.of(course)
        every { records.countByUserIdAndCourseIdAndCompletedTrue(1, 7) } returns 0L
    }

    @Test
    fun staleAndDuplicateWritesPreserveProgress() {
        every { enrollments.findLockedByUserIdAndCourseId(1, 7) } returns mockk<EnrollmentEntity>()
        var stored: LessonProgressEntity? = null
        every { records.findByUserIdAndLessonId(1, 3) } answers { stored }
        every { records.save(any()) } answers { firstArg<LessonProgressEntity>().also { stored = it } }
        fun write(done: Boolean?, seconds: Int?) {
            service.updateLessonProgress(1, 3, UpdateProgressRequest(done, seconds))
        }
        write(false, -1)
        assertEquals(0, stored!!.lastPositionSeconds)
        write(true, 42)
        write(false, 10)
        assertTrue(stored!!.completed)
        assertEquals(42, stored!!.lastPositionSeconds)
        write(null, 80)
        write(true, 80)
        assertEquals(80, stored!!.lastPositionSeconds)
        assertTrue(stored!!.completed)
    }

    @Test
    fun missingEnrollmentCannotWrite() {
        every { enrollments.findLockedByUserIdAndCourseId(1, 7) } returns null
        assertThrows(ForbiddenException::class.java) {
            service.updateLessonProgress(1, 3, UpdateProgressRequest(true, 5))
        }
        verify { records wasNot Called }
    }
}
