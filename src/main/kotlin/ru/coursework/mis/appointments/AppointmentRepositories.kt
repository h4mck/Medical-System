package ru.coursework.mis.appointments

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.*
import org.springframework.data.repository.query.Param
import java.time.Instant

interface SlotRepository : JpaRepository<AppointmentSlot, Long> {
    @EntityGraph(attributePaths = ["doctor"])
    @Query("select s from AppointmentSlot s where s.startsAt >= :start and s.startsAt < :end and (:doctorId is null or s.doctor.id = :doctorId) order by s.startsAt, s.doctor.fullName")
    fun forDay(@Param("start") start: Instant, @Param("end") end: Instant, @Param("doctorId") doctorId: Long?): List<AppointmentSlot>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AppointmentSlot s where s.id = :id")
    fun lockById(@Param("id") id: Long): AppointmentSlot?
    fun existsByDoctorIdAndStartsAt(doctorId: Long, startsAt: Instant): Boolean
}

interface AppointmentRepository : JpaRepository<Appointment, Long> {
    fun existsBySlotIdAndStatusNot(slotId: Long, status: AppointmentStatus): Boolean
    @Query("select a.slot.id from Appointment a where a.id = :id")
    fun slotId(@Param("id") id: Long): Long?
    @Query("select a.slot.id from Appointment a where a.status <> :cancelled and a.slot.startsAt >= :start and a.slot.startsAt < :end")
    fun occupiedSlots(@Param("start") start: Instant, @Param("end") end: Instant, @Param("cancelled") cancelled: AppointmentStatus): List<Long>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a where a.id = :id")
    fun lockById(@Param("id") id: Long): Appointment?

    @EntityGraph(attributePaths = ["slot", "slot.doctor", "patient"])
    @Query("select a from Appointment a where a.patient.id = :patientId order by a.slot.startsAt desc")
    fun forPatient(@Param("patientId") patientId: Long): List<Appointment>

    @EntityGraph(attributePaths = ["slot", "slot.doctor", "patient"])
    @Query("select a from Appointment a where a.slot.doctor.id = :doctorId and a.slot.startsAt >= :start and a.slot.startsAt < :end order by a.slot.startsAt")
    fun forDoctor(@Param("doctorId") doctorId: Long, @Param("start") start: Instant, @Param("end") end: Instant): List<Appointment>

    fun existsByPatientIdAndSlotDoctorIdAndStatusIn(patientId: Long, doctorId: Long, statuses: Collection<AppointmentStatus>): Boolean
}
