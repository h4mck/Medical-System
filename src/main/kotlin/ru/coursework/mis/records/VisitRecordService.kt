package ru.coursework.mis.records

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.coursework.mis.appointments.AppointmentService
import ru.coursework.mis.common.*
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.util.Locale

data class VisitRecordView(val date: String, val doctorName: String, val specialty: String, val complaints: String, val conclusion: String, val recommendations: String)

@Service
@Transactional(readOnly = true)
class VisitRecordService(private val records: VisitRecordRepository, private val appointments: AppointmentService, private val clock: Clock) {
    private val log = LoggerFactory.getLogger(javaClass)
    fun history(actor: Actor, patientId: Long): List<VisitRecordView> {
        requireRole(actor, Role.DOCTOR)
        appointments.assertPatientAccess(actor, patientId)
        log.info("audit action=record.read actor={} object={} outcome=success", actor.userId, patientId)
        return records.history(patientId).map {
            VisitRecordView(it.appointment.slot.startsAt.atZone(clock.zone).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru"))),
                it.appointment.slot.doctor.fullName, it.appointment.slot.doctor.specialty, it.complaints, it.conclusion, it.recommendations)
        }
    }
    @Transactional
    fun complete(actor: Actor, appointmentId: Long, complaints: String, conclusion: String, recommendations: String) {
        requireRole(actor, Role.DOCTOR)
        if (listOf(complaints, conclusion, recommendations).any { it.trim().length !in 2..4000 }) {
            throw BusinessException("Заполните все поля результата: от 2 до 4000 символов в каждом.")
        }
        val appointment = appointments.lockForCompletion(actor, appointmentId)
        appointment.complete()
        records.saveAndFlush(VisitRecord(appointment, complaints.trim(), conclusion.trim(), recommendations.trim(), clock.instant()))
        log.info("audit action=record.create actor={} object={} outcome=success", actor.userId, appointmentId)
    }
}
