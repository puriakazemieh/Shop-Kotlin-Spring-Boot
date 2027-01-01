package com.kazemieh.shop.clinic.api.dto

import com.kazemieh.shop.clinic.persistence.entity.AppointmentStatus
import java.math.BigDecimal
import java.time.OffsetDateTime

// ---------- Public catalog ----------
data class TherapistSummaryResponse(
    val id: Long,
    val name: String,
    val slug: String,
    val specialty: String?,
    val photoUrl: String?,
    val sessionPrice: BigDecimal,
    val availableSlotCount: Int,
    /** آیا رزرو نیازمندِ خریدِ محصولِ لینک‌شده است (therapist.productId != null). */
    val requiresPurchase: Boolean = false,
    /** اسلاگِ محصولِ فروشگاه برای لینک‌کردنِ مستقیم به صفحه‌ی خرید (اگر لینک شده باشد). */
    val productSlug: String? = null,
    /** تعدادِ اعتبارِ جلسه‌ی باقی‌مانده‌ی کاربرِ لاگین‌شده (اگر لاگین نباشد یا نیازی نباشد، 0). */
    val sessionCredits: Int = 0
)

data class SlotResponse(
    val id: Long,
    val startTime: OffsetDateTime,
    val endTime: OffsetDateTime,
    /** برچسب‌های آماده‌ی نمایش (سمتِ سرور محاسبه می‌شوند تا کلاینت درگیرِ پارس تاریخ نشود). */
    val dayLabel: String,
    val timeLabel: String,
    /** ظرفیتِ کل و باقی‌مانده — بیش‌تر از ۱ یعنی جلسه‌ی گروهی. */
    val capacity: Int = 1,
    val remainingCapacity: Int = 1
)

data class TherapistDetailResponse(
    val id: Long,
    val name: String,
    val slug: String,
    val specialty: String?,
    val bio: String?,
    val photoUrl: String?,
    val sessionPrice: BigDecimal,
    val sessionDurationMinutes: Int,
    val slots: List<SlotResponse>,
    val requiresPurchase: Boolean = false,
    val productSlug: String? = null,
    val sessionCredits: Int = 0,
    val mode: String = "ONLINE",
    val location: String? = null,
    /** لینکِ محصولِ فروشگاه (اگر باشد) — برای نمایشِ بخشِ نظراتِ همان محصول با برچسبِ «نظرِ مراجعان». */
    val productId: Long? = null
)

// ---------- Appointments ----------
data class BookAppointmentRequest(
    val slotId: Long,
    val notes: String? = null
)

data class AppointmentResponse(
    val id: Long,
    val therapistName: String,
    val therapistPhotoUrl: String?,
    val status: AppointmentStatus,
    val dayLabel: String,
    val timeLabel: String,
    /** برای حالتِ ONLINE: لینکِ اتاقِ تماس. برای PHONE: همین فیلد شماره‌تماس را نگه می‌دارد. */
    val videoRoomUrl: String?,
    /** آیا کاربر می‌تواند واردِ جلسه شود (تأییدشده و لینک/شماره آماده). */
    val canJoin: Boolean,
    val notes: String?,
    /** نحوه‌ی برگزاریِ این جلسه (ONLINE/IN_PERSON/PHONE) — برای تطبیقِ برچسبِ UI. */
    val mode: String = "ONLINE"
)

// ---------- Admin ----------
data class AdminCreateTherapistRequest(
    val name: String,
    val slug: String,
    val specialty: String? = null,
    val bio: String? = null,
    val photoUrl: String? = null,
    val sessionPrice: BigDecimal = BigDecimal.ZERO,
    val sessionDurationMinutes: Int = 45,
    val productId: Long? = null,
    val messagingProductId: Long? = null,
    val isActive: Boolean = true,
    val mode: String = "ONLINE",
    val location: String? = null
)

data class AdminUpdateTherapistRequest(
    val name: String? = null,
    val specialty: String? = null,
    val bio: String? = null,
    val photoUrl: String? = null,
    val sessionPrice: BigDecimal? = null,
    val sessionDurationMinutes: Int? = null,
    val isActive: Boolean? = null,
    val mode: String? = null,
    val location: String? = null,
    val messagingProductId: Long? = null
)

data class AdminAddSlotRequest(
    val startTime: OffsetDateTime,
    val endTime: OffsetDateTime,
    /** بیش‌تر از ۱ یعنی جلسه‌ی گروهی. */
    val capacity: Int = 1
)

/**
 * تولیدِ خودکارِ بازه‌ها: بازه‌ی کاری [windowStart, windowEnd] به قطعاتِ slotMinutes
 * (پیش‌فرض = مدتِ جلسه‌ی درمانگر) تقسیم می‌شود.
 */
data class AdminGenerateSlotsRequest(
    val windowStart: OffsetDateTime,
    val windowEnd: OffsetDateTime,
    val slotMinutes: Int? = null,
    val capacity: Int = 1
)

/** برای حالتِ ONLINE این فیلد لینکِ اتاقِ تماس است؛ برای PHONE همین فیلد شماره‌تماس را نگه می‌دارد. */
data class AdminConfirmAppointmentRequest(
    val videoRoomUrl: String
)

// ---------- Patient notes (حساس) ----------
data class AdminAddPatientNoteRequest(
    val note: String
)

data class PatientNoteResponse(
    val id: Long,
    val appointmentId: Long,
    val counselorId: Long,
    val note: String,
    val createdAt: String
)

data class AdminSlotResponse(
    val id: Long,
    val startTime: OffsetDateTime,
    val endTime: OffsetDateTime,
    val isBooked: Boolean,
    val capacity: Int = 1,
    val bookedCount: Int = 0
)

data class AdminAppointmentResponse(
    val id: Long,
    val userId: Long,
    val therapistId: Long,
    val therapistName: String,
    val status: AppointmentStatus,
    val dayLabel: String,
    val timeLabel: String,
    val videoRoomUrl: String?,
    val notes: String?,
    /** نحوه‌ی برگزاریِ این جلسه (ONLINE/IN_PERSON/PHONE) — برای تطبیقِ برچسبِ فرمِ تأیید. */
    val mode: String = "ONLINE"
)

// ---------- پرونده‌ی مراجع + CRMِ سبک (فقط ادمین/مشاور) ----------

/** یک ردیفِ لیستِ مراجعانِ یک درمانگر (کارتِ CRM). */
data class AdminPatientSummaryResponse(
    val userId: Long,
    val userName: String,
    val therapistId: Long,
    val appointmentCount: Int,
    val lastAppointmentAt: String?,
    val tags: List<String> = emptyList()
)

data class AdminSetPatientTagsRequest(
    val tags: List<String> = emptyList()
)

/** یک نوبتِ گذشته/آینده‌ی همین مراجع، برای نمایش در پرونده. */
data class PatientFileAppointmentResponse(
    val id: Long,
    val status: AppointmentStatus,
    val dayLabel: String,
    val timeLabel: String,
    val notes: List<PatientNoteResponse> = emptyList()
)

/** یک نتیجه‌ی تستِ روان‌شناسیِ همین مراجع (اگر عمودیِ تست فعال باشد). */
data class PatientFileTestResultResponse(
    val testTitle: String,
    val totalScore: Int?,
    val interpretation: String?,
    val completedAt: String?
)

/** پرونده‌ی کاملِ مراجع: نوبت‌ها + یادداشت‌ها + نتایجِ تست، همه در یک نما. */
data class PatientFileResponse(
    val userId: Long,
    val userName: String,
    val therapistId: Long,
    val tags: List<String> = emptyList(),
    val appointments: List<PatientFileAppointmentResponse> = emptyList(),
    val testResults: List<PatientFileTestResultResponse> = emptyList()
)

// ---------- ثبتِ روزانه‌ی خلق‌وخو (Phase X) ----------
data class MoodCheckInRequest(
    val moodScore: Int,
    val note: String? = null
)

data class MoodCheckInResponse(
    val id: Long,
    val moodScore: Int,
    val note: String?,
    val createdAt: String?
)

// ---------- درخواستِ تعویضِ درمانگر (Phase X) ----------
data class SwitchRequestRequest(
    val fromTherapistId: Long,
    val toTherapistId: Long? = null,
    val reason: String? = null
)

data class SwitchRequestResponse(
    val id: Long,
    val fromTherapistId: Long,
    val fromTherapistName: String,
    val toTherapistId: Long?,
    val toTherapistName: String?,
    val reason: String?,
    val status: String,
    val adminNote: String?,
    val createdAt: String?
)

data class AdminSwitchRequestResponse(
    val id: Long,
    val userId: Long,
    val userName: String?,
    val fromTherapistId: Long,
    val fromTherapistName: String,
    val toTherapistId: Long?,
    val toTherapistName: String?,
    val reason: String?,
    val status: String,
    val adminNote: String?,
    val createdAt: String?
)

data class AdminReviewSwitchRequest(
    val approve: Boolean,
    val adminNote: String? = null
)

// ---------- رسیدِ جلسه، آماده برایِ ارائه به بیمه (Phase X) ----------
data class SessionReceiptResponse(
    val appointmentId: Long,
    val patientName: String,
    val therapistName: String,
    val therapistSpecialty: String?,
    val sessionMode: String,
    val sessionDate: String,
    val sessionDurationMinutes: Int,
    val amountPaid: java.math.BigDecimal
)

// ---------- پیام‌رسانیِ امنِ بینِ‌جلسه‌ای (Phase Y) ----------
data class SendMessageRequest(
    val body: String
)

data class ClinicMessagePageResponse(
    val items: List<ClinicMessageResponse>,
    val nextCursor: String?,
    val schemaVersion: Int = 1,
)

data class ClinicMessageResponse(
    val id: Long,
    val senderType: String,
    val body: String,
    val createdAt: String?
)

// ---------- تکلیف/تمرینِ بینِ‌جلسه‌ای (Phase Y) ----------
data class AssignHomeworkRequest(
    val title: String,
    val description: String? = null,
    val dueDate: OffsetDateTime? = null
)

data class HomeworkResponse(
    val id: Long,
    val therapistId: Long,
    val therapistName: String,
    val title: String,
    val description: String?,
    val status: String,
    val dueDate: String?,
    val completedAt: String?,
    val createdAt: String?
)

// ---------- یادداشتِ روزانه (ژورنال) — Phase Y ----------
data class JournalEntryRequest(
    val content: String,
    val sharedWithTherapistId: Long? = null
)

data class JournalEntryResponse(
    val id: Long,
    val content: String,
    val sharedWithTherapistId: Long?,
    val createdAt: String?
)

// ---------- پرسشنامه‌ی تطبیقِ درمانگر (Phase Y) ----------
data class TherapistMatchQuestionResponse(
    val id: Long,
    val questionText: String,
    val tag: String
)

data class AdminCreateMatchQuestionRequest(
    val questionText: String,
    val tag: String,
    val displayOrder: Int = 0
)

data class SubmitTherapistMatchRequest(
    val selectedTags: List<String>
)

data class TherapistMatchResultResponse(
    val therapist: TherapistSummaryResponse,
    val matchScore: Int
)

// ---------- پلنِ اشتراکِ پیام‌رسانیِ نامحدود (Phase Y) ----------
data class MessagingPlanStatusResponse(
    val therapistId: Long,
    val active: Boolean,
    val freeMessagesRemaining: Int,
    val messagePageSchemaVersion: Int = 1,
)

// ---------- بسته‌ی مشاوره‌ی سازمانی (Phase Y) ----------
data class BuyClinicSeatsRequest(
    val therapistId: Long,
    val sessionCount: Int,
    val count: Int
)

data class AssignClinicSeatRequest(
    val therapistId: Long,
    val email: String
)

data class ClinicSeatResponse(
    val id: Long,
    val organizationId: Long,
    val therapistId: Long,
    val sessionCount: Int,
    val assignedUserId: Long?,
    val assignedEmail: String?,
    val assignedAt: String?
)
