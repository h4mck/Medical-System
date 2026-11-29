package ru.coursework.mis.appointments

import jakarta.persistence.*
import ru.coursework.mis.registry.Doctor
import ru.coursework.mis.registry.Patient
import java.time.Instant

enum class AppointmentStatus(val title: String) { BOOKED("Запланирован"), CANCELLED("Отменён"), COMPLETED("Завершён") }

@Entity
@Table(name = "appointment_slots")
class AppointmentSlot(
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "doctor_id", nullable = false) var doctor: Doctor,
    @Column(name = "starts_at", nullable = false) var startsAt: Instant,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

@Entity
@Table(name = "appointments")
class Appointment(
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "slot_id", nullable = false) var slot: AppointmentSlot,
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "patient_id", nullable = false) var patient: Patient,
    @Column(name = "created_by", nullable = false) var createdBy: Long,
    @Column(name = "created_at", nullable = false) var createdAt: Instant,
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) var status: AppointmentStatus = AppointmentStatus.BOOKED,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
) {
    fun cancel() {
        if (status != AppointmentStatus.BOOKED) throw ru.coursework.mis.common.BusinessException("Можно отменить только запланированный приём.")
        status = AppointmentStatus.CANCELLED
    }
    fun complete() {
        if (status != AppointmentStatus.BOOKED) throw ru.coursework.mis.common.BusinessException("Приём уже завершён или отменён.")
        status = AppointmentStatus.COMPLETED
    }
}
