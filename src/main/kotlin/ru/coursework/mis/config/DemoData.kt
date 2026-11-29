package ru.coursework.mis.config

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import ru.coursework.mis.access.*
import ru.coursework.mis.common.Role
import ru.coursework.mis.registry.*
import java.time.*

@Component
@ConditionalOnProperty(prefix = "app.demo", name = ["enabled"], havingValue = "true")
class DemoData(
    private val users: UserRepository, private val accounts: UserService,
    private val patients: PatientRepository, private val doctors: DoctorRepository,
    @param:Value("\${app.demo.password}") private val password: String,
) : ApplicationRunner {
    @Transactional
    override fun run(args: ApplicationArguments) {
        if (users.count() != 0L) return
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
}
