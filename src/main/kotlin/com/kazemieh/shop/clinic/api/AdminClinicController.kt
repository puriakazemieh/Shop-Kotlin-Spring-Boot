package com.kazemieh.shop.clinic.api

import com.kazemieh.shop.clinic.api.dto.*
import com.kazemieh.shop.clinic.application.AdminClinicService
import com.kazemieh.shop.clinic.application.ClinicHomeworkService
import com.kazemieh.shop.clinic.application.ClinicMessageService
import com.kazemieh.shop.clinic.application.JournalService
import com.kazemieh.shop.clinic.application.TherapistMatchService
import com.kazemieh.shop.shared.security.UserPrincipal
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/admin/therapists")
@PreAuthorize("hasRole('ADMIN')")
class AdminClinicController(
    private val adminClinicService: AdminClinicService,
    private val messageService: ClinicMessageService,
    private val homeworkService: ClinicHomeworkService,
    private val journalService: JournalService,
    private val therapistMatchService: TherapistMatchService
) {

    @GetMapping
    fun list(): List<TherapistSummaryResponse> = adminClinicService.listTherapists()

    @PostMapping
    fun create(@RequestBody req: AdminCreateTherapistRequest): Map<String, Long> =
        mapOf("id" to adminClinicService.createTherapist(req))

    @PatchMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun update(@PathVariable id: Long, @RequestBody req: AdminUpdateTherapistRequest) =
        adminClinicService.updateTherapist(id, req)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable id: Long) = adminClinicService.deleteTherapist(id)

    @PostMapping("/{therapistId}/slots")
    fun addSlot(@PathVariable therapistId: Long, @RequestBody req: AdminAddSlotRequest): Map<String, Long> =
        mapOf("id" to adminClinicService.addSlot(therapistId, req))

    /** تولیدِ خودکارِ بازه‌ها از یک بازه‌ی کاری. */
    @PostMapping("/{therapistId}/generate-slots")
    fun generateSlots(@PathVariable therapistId: Long, @RequestBody req: AdminGenerateSlotsRequest): Map<String, Int> =
        mapOf("created" to adminClinicService.generateSlots(therapistId, req))

    @GetMapping("/{therapistId}/slots")
    fun listSlots(@PathVariable therapistId: Long): List<AdminSlotResponse> =
        adminClinicService.listSlots(therapistId)

    // ---- Appointments (admin) ----
    @GetMapping("/appointments")
    fun listAppointments(): List<AdminAppointmentResponse> = adminClinicService.listAppointments()

    @PostMapping("/appointments/{id}/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun confirmAppointment(@PathVariable id: Long, @RequestBody req: AdminConfirmAppointmentRequest) =
        adminClinicService.confirmAppointment(id, req)

    @PostMapping("/appointments/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun completeAppointment(@PathVariable id: Long) = adminClinicService.completeAppointment(id)

    // ---- Patient notes (حساس؛ فقط ادمین/مشاور) ----
    @GetMapping("/appointments/{id}/notes")
    fun listNotes(@PathVariable id: Long): List<PatientNoteResponse> =
        adminClinicService.listPatientNotes(id)

    @PostMapping("/appointments/{id}/notes")
    fun addNote(
        @AuthenticationPrincipal principal: UserPrincipal,
        @PathVariable id: Long,
        @RequestBody req: AdminAddPatientNoteRequest
    ): Map<String, Long> = mapOf("id" to adminClinicService.addPatientNote(principal.id, id, req))

    // ---- CRMِ سبکِ مراجعان + پرونده‌ی کاملِ مراجع ----
    @GetMapping("/{therapistId}/patients")
    fun listPatients(@PathVariable therapistId: Long): List<AdminPatientSummaryResponse> =
        adminClinicService.listPatients(therapistId)

    @PutMapping("/{therapistId}/patients/{userId}/tags")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setPatientTags(
        @PathVariable therapistId: Long,
        @PathVariable userId: Long,
        @RequestBody req: AdminSetPatientTagsRequest
    ) = adminClinicService.setPatientTags(therapistId, userId, req)

    @GetMapping("/{therapistId}/patients/{userId}")
    fun getPatientFile(@PathVariable therapistId: Long, @PathVariable userId: Long): PatientFileResponse =
        adminClinicService.getPatientFile(therapistId, userId)

    // ---- پیام‌رسانیِ امنِ بینِ‌جلسه‌ای (به‌عنوانِ درمانگر) ----
    @GetMapping("/{therapistId}/patients/{userId}/messages")
    fun listMessages(@PathVariable therapistId: Long, @PathVariable userId: Long): List<ClinicMessageResponse> =
        messageService.listThread(therapistId, userId)

    @GetMapping("/{therapistId}/patients/{userId}/messages/page")
    fun listMessagePage(
        @PathVariable therapistId: Long,
        @PathVariable userId: Long,
        @RequestParam(required = false) limit: String?,
        @RequestParam(required = false) cursor: String?,
    ): ResponseEntity<ClinicMessagePageResponse> =
        ResponseEntity.ok().cacheControl(CacheControl.noStore().cachePrivate())
            .body(messageService.listThreadPage(therapistId, userId, limit ?: "50", cursor))

    @PostMapping("/{therapistId}/patients/{userId}/messages")
    fun sendMessage(
        @PathVariable therapistId: Long,
        @PathVariable userId: Long,
        @RequestBody request: SendMessageRequest
    ): ClinicMessageResponse = messageService.sendAsTherapist(therapistId, userId, request.body)

    // ---- تکلیف/تمرینِ بینِ‌جلسه‌ای ----
    @GetMapping("/{therapistId}/patients/{userId}/homework")
    fun listHomework(@PathVariable therapistId: Long, @PathVariable userId: Long): List<HomeworkResponse> =
        homeworkService.listForPatient(therapistId, userId)

    @PostMapping("/{therapistId}/patients/{userId}/homework")
    fun assignHomework(
        @PathVariable therapistId: Long,
        @PathVariable userId: Long,
        @RequestBody request: AssignHomeworkRequest
    ): HomeworkResponse = homeworkService.assign(therapistId, userId, request)

    // ---- یادداشت‌هایِ روزانه‌یِ به‌اشتراک‌گذاشته‌شده ----
    @GetMapping("/{therapistId}/patients/{userId}/journal")
    fun sharedJournal(@PathVariable therapistId: Long, @PathVariable userId: Long): List<JournalEntryResponse> =
        journalService.listSharedWithTherapist(therapistId, userId)

    // ---- مدیریتِ پرسشنامه‌ی تطبیقِ درمانگر ----
    @GetMapping("/match-questions")
    fun listMatchQuestions(): List<TherapistMatchQuestionResponse> = therapistMatchService.listQuestions()

    @PostMapping("/match-questions")
    fun createMatchQuestion(@RequestBody request: AdminCreateMatchQuestionRequest): TherapistMatchQuestionResponse =
        therapistMatchService.createQuestion(request.questionText, request.tag, request.displayOrder)

    @DeleteMapping("/match-questions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun deleteMatchQuestion(@PathVariable id: Long) = therapistMatchService.deleteQuestion(id)
}
