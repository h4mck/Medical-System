package ru.coursework.mis.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import ru.coursework.mis.access.*
import ru.coursework.mis.appointments.*
import ru.coursework.mis.common.Role
import ru.coursework.mis.registry.*
import java.time.*

@Component
@ConditionalOnProperty(prefix = "app.demo", name = ["enabled"], havingValue = "true")
class DemoData(
    private val users: UserRepository, private val accounts: UserService,
    private val patients: PatientRepository, private val doctors: DoctorRepository,
    private val slots: SlotRepository, private val appointments: AppointmentRepository,
    private val clock: Clock,
    @param:Value("\${app.demo.password}") private val password: String,
) : ApplicationRunner {
    @Transactional
    override fun run(args: ApplicationArguments) {
        if (users.count() == 0L) {
            accounts.create("admin", password, Role.ADMIN)
            val doctorUser = accounts.create("doctor", password, Role.DOCTOR)
            val doctorUser2 = accounts.create("doctor2", password, Role.DOCTOR)
            doctors.save(Doctor(doctorUser.id, "Елена Сергеевна Волкова", "Терапевт"))
            doctors.save(Doctor(doctorUser2.id, "Андрей Игоревич Соколов", "Кардиолог"))
            val patientUser = accounts.create("patient", password, Role.PATIENT)
            val patientUser2 = accounts.create("patient2", password, Role.PATIENT)
            patients.save(Patient(patientUser.id, "МК-000001", "Анна Михайловна Лебедева", LocalDate.of(1998, 5, 14), "+7 (999) 123-45-67"))
            patients.save(Patient(patientUser2.id, "МК-000002", "Михаил Павлович Орлов", LocalDate.of(1985, 11, 3), "+7 (999) 234-56-78"))
        }
        if (slots.count() != 0L) return
        val admin = users.findByLogin("admin") ?: return
        val patientUser = users.findByLogin("patient") ?: return
        val patientUser2 = users.findByLogin("patient2") ?: return
        val doctor = doctors.findByUserId(users.findByLogin("doctor")?.id ?: return) ?: return
        val doctor2 = doctors.findByUserId(users.findByLogin("doctor2")?.id ?: return) ?: return
        val patient = patients.findByUserId(patientUser.id) ?: return
        val patient2 = patients.findByUserId(patientUser2.id) ?: return
        val today = LocalDate.now(clock)
        for (dayOffset in 0L..7L) {
            for (hour in listOf(9, 10, 11, 14, 15, 16)) {
                for (d in listOf(doctor, doctor2)) {
                    slots.save(AppointmentSlot(d, today.plusDays(dayOffset).atTime(hour, 0).atZone(clock.zone).toInstant()))
                    slots.save(AppointmentSlot(d, today.plusDays(dayOffset).atTime(hour, 30).atZone(clock.zone).toInstant()))
                }
            }
        }
        val past = slots.save(AppointmentSlot(doctor, today.minusDays(1).atTime(11, 0).atZone(clock.zone).toInstant()))
        appointments.save(Appointment(past, patient2, admin.id, clock.instant().minusSeconds(172800)))
        val future = slots.findAll().first { it.doctor.id == doctor.id && it.startsAt == today.plusDays(1).atTime(10, 0).atZone(clock.zone).toInstant() }
        appointments.save(Appointment(future, patient, patientUser.id, clock.instant()))
    }
}
