package com.kazemieh.shop.academy

import com.kazemieh.shop.academy.api.dto.UpdateProgressRequest
import com.kazemieh.shop.academy.application.CourseService
import com.kazemieh.shop.academy.persistence.*
import com.kazemieh.shop.academy.persistence.entity.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.test.context.ActiveProfiles
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class CourseProgressDatabaseTest {
    companion object {
        @Container
        @ServiceConnection
        val postgresContainer = PostgreSQLContainer("postgres:15-alpine")
    }

    @Autowired lateinit var courses: CourseRepository
    @Autowired lateinit var enrollments: EnrollmentRepository
    @Autowired lateinit var records: LessonProgressRepository
    @Autowired lateinit var service: CourseService

    @Test
    fun firstConcurrentWritesKeepBothCompletionAndHighestPosition() {
        val course = CourseEntity(title = "Concurrent playback", slug = "race-021a")
        val section = CourseSectionEntity(course = course, title = "Section")
        val lesson = LessonEntity(section = section, title = "Lesson")
        section.lessons.add(lesson)
        course.sections.add(section)
        courses.saveAndFlush(course)
        enrollments.saveAndFlush(EnrollmentEntity(userId = 6789, course = course))
        val pool = Executors.newFixedThreadPool(2)
        try {
            val barrier = CyclicBarrier(2)
            val writes = listOf(UpdateProgressRequest(true, 10), UpdateProgressRequest(false, 80))
            writes.map { request ->
                pool.submit {
                    barrier.await(10, TimeUnit.SECONDS)
                    service.updateLessonProgress(6789, lesson.id, request)
                }
            }.forEach { it.get(30, TimeUnit.SECONDS) }
            val stored = requireNotNull(records.findByUserIdAndLessonId(6789, lesson.id))
            assertTrue(stored.completed)
            assertEquals(80, stored.lastPositionSeconds)
        } finally {
            pool.shutdownNow()
        }
    }
}
