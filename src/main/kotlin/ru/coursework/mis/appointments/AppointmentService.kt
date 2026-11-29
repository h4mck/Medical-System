package ru.coursework.mis.appointments

import org.slf4j.LoggerFactory
import org.springframework.security.access.AccessDeniedException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.coursework.mis.common.*
import ru.coursework.mis.registry.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SlotView(val id: Long, val doctorId: Long, val doctorName: String, val specialty: String, val time: String, val available: Boolean)
data class AppointmentView(
    val id: Long, val patientId: Long, val patientName: String, val doctorName: String, val specialty: String,
    val date: String, val time: String, val status: AppointmentStatus, val cancellable: Boolean, val completable: Boolean,
)

@Service
@Transactional(readOnly = true)
class AppointmentService(
    private val slots: SlotRepository,
    private val appointments: AppointmentRepository,
    private val registry: RegistryService,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val dateFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
    private fun bounds(date: LocalDate) = date.atStartOfDay(clock.zone).toInstant() to date.plusDays(1).atStartOfDay(clock.zone).toInstant()

    fun today(): LocalDate = LocalDate.now(clock)
    fun schedule(actor: Actor, date: LocalDate, doctorId: Long?): List<SlotView> {
        requireRole(actor, Role.ADMIN, Role.PATIENT)
        val (start, end) = bounds(date)
        val occupied = appointments.occupiedSlots(start, end, AppointmentStatus.CANCELLED).toSet()
        return slots.forDay(start, end, doctorId).map {
            SlotView(it.id, it.doctor.id, it.doctor.fullName, it.doctor.specialty,
                it.startsAt.atZone(clock.zone).format(timeFormat), it.id !in occupied && it.startsAt.isAfter(clock.instant()))
        }
    }

    @Transactional
    fun createSlot(actor: Actor, doctorId: Long, date: LocalDate, time: LocalTime): Long {
        requireRole(actor, Role.ADMIN)
        if (time.minute !in listOf(0, 30) || time.second != 0 || time.nano != 0) throw BusinessException("Начало приёма должно быть в :00 или :30.")
        val instant = date.atTime(time).atZone(clock.zone).toInstant()
        if (!instant.isAfter(clock.instant())) throw BusinessException("Выберите будущее время.")
        if (slots.existsByDoctorIdAndStartsAt(doctorId, instant)) throw BusinessException("У врача уже есть такой интервал.")
        val saved = slots.saveAndFlush(AppointmentSlot(registry.doctorEntity(doctorId), instant))
        log.info("audit action=slot.create actor={} object={} outcome=success", actor.userId, saved.id)
        return saved.id
    }

    @Transactional
    fun book(actor: Actor, slotId: Long, requestedPatientId: Long? = null): Long {
        requireRole(actor, Role.ADMIN, Role.PATIENT)
        val patientId = if (actor.role == Role.PATIENT) registry.patientForUser(actor).id
            else requestedPatientId ?: throw BusinessException("Выберите пациента.")
        val slot = slots.lockById(slotId) ?: missing()
        if (!slot.startsAt.isAfter(clock.instant())) throw BusinessException("На прошедшее время записаться нельзя.")
        if (appointments.existsBySlotIdAndStatusNot(slotId, AppointmentStatus.CANCELLED)) throw BusinessException("Это время уже занято. Выберите другой интервал.")
        val saved = appointments.saveAndFlush(Appointment(slot, registry.patientEntity(patientId), actor.userId, clock.instant()))
        log.info("audit action=appointment.book actor={} object={} outcome=success", actor.userId, saved.id)
        return saved.id
    }

    fun ownAppointments(actor: Actor): List<AppointmentView> {
        requireRole(actor, Role.PATIENT)
        return appointments.forPatient(registry.patientForUser(actor).id).map { view(it) }
    }
    fun doctorAppointments(actor: Actor, date: LocalDate): List<AppointmentView> {
        requireRole(actor, Role.DOCTOR)
        val (start, end) = bounds(date)
        return appointments.forDoctor(registry.doctorForUser(actor).id, start, end).map { view(it) }
    }
    fun assertPatientAccess(actor: Actor, patientId: Long) {
        requireRole(actor, Role.ADMIN, Role.DOCTOR)
        if (actor.role == Role.DOCTOR && !appointments.existsByPatientIdAndSlotDoctorIdAndStatusIn(
                patientId, registry.doctorForUser(actor).id, listOf(AppointmentStatus.BOOKED, AppointmentStatus.COMPLETED))) {
            throw AccessDeniedException("Пациент не назначен этому врачу")
        }
    }
    fun patientAppointments(actor: Actor, patientId: Long): List<AppointmentView> {
        assertPatientAccess(actor, patientId)
        return appointments.forPatient(patientId).map { view(it) }
    }
    fun patientCard(actor: Actor, patientId: Long): PatientSummary {
        assertPatientAccess(actor, patientId)
        return registry.patient(patientId)
    }
    fun appointmentForRecord(actor: Actor, id: Long): AppointmentView {
        val appointment = appointments.findById(id).orElseGet { missing() }
        checkDoctor(actor, appointment)
        checkCanComplete(appointment)
        return view(appointment)
    }

    @Transactional
    fun cancel(actor: Actor, id: Long): Long {
        requireRole(actor, Role.ADMIN, Role.PATIENT)
        val appointment = lock(id)
        if (actor.role == Role.PATIENT && appointment.patient.userId != actor.userId) throw AccessDeniedException("Чужая запись")
        if (!appointment.slot.startsAt.isAfter(clock.instant())) throw BusinessException("Время приёма уже наступило. Отмена недоступна.")
        appointment.cancel()
        appointments.flush()
        log.info("audit action=appointment.cancel actor={} object={} outcome=success", actor.userId, id)
        return appointment.patient.id
    }

    @Transactional
    fun lockForCompletion(actor: Actor, id: Long): Appointment {
        requireRole(actor, Role.DOCTOR)
        val appointment = lock(id)
        checkDoctor(actor, appointment)
        checkCanComplete(appointment)
        return appointment
    }
    private fun lock(id: Long): Appointment {
        val slotId = appointments.slotId(id) ?: missing()
        slots.lockById(slotId) ?: missing()
        return appointments.lockById(id) ?: missing()
    }
    private fun checkDoctor(actor: Actor, appointment: Appointment) {
        requireRole(actor, Role.DOCTOR)
        if (appointment.slot.doctor.userId != actor.userId) throw AccessDeniedException("Чужой приём")
    }
    private fun checkCanComplete(appointment: Appointment) {
        if (appointment.status != AppointmentStatus.BOOKED) throw BusinessException("Приём уже завершён или отменён.")
        if (appointment.slot.startsAt.isAfter(clock.instant())) throw BusinessException("Результат можно сохранить после начала приёма.")
    }
    private fun view(a: Appointment): AppointmentView {
        val time = a.slot.startsAt.atZone(clock.zone)
        return AppointmentView(a.id, a.patient.id, a.patient.fullName, a.slot.doctor.fullName, a.slot.doctor.specialty,
            time.format(dateFormat), time.format(timeFormat), a.status,
            a.status == AppointmentStatus.BOOKED && a.slot.startsAt.isAfter(clock.instant()),
            a.status == AppointmentStatus.BOOKED && !a.slot.startsAt.isAfter(clock.instant()))
    }
}
