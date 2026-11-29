package ru.coursework.mis.registry

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.coursework.mis.access.UserService
import ru.coursework.mis.common.*
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

data class PatientSummary(val id: Long, val number: String, val fullName: String, val birthDate: LocalDate, val phone: String)
data class DoctorSummary(val id: Long, val fullName: String, val specialty: String)
fun Patient.summary() = PatientSummary(id, medicalRecordNumber, fullName, birthDate, phone)
fun Doctor.summary() = DoctorSummary(id, fullName, specialty)

@Service
@Transactional(readOnly = true)
class RegistryService(
    private val patients: PatientRepository,
    private val doctors: DoctorRepository,
    private val accounts: UserService,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun listPatients(actor: Actor, query: String = ""): List<PatientSummary> {
        requireRole(actor, Role.ADMIN)
        return patients.findByFullNameContainingIgnoreCaseOrderByFullNameAsc(query.trim().take(160)).map { it.summary() }
    }
    fun doctors() = doctors.findAllByOrderByFullNameAsc().map { it.summary() }
    fun patient(id: Long) = patients.findById(id).orElseGet { missing() }.summary()
    fun patientEntity(id: Long) = patients.findById(id).orElseGet { missing() }
    fun doctorEntity(id: Long) = doctors.findById(id).orElseGet { missing() }
    fun patientForUser(actor: Actor) = patients.findByUserId(actor.userId)?.summary() ?: missing()
    fun doctorForUser(actor: Actor) = doctors.findByUserId(actor.userId)?.summary() ?: missing()
    fun displayName(actor: Actor) = when (actor.role) {
        Role.PATIENT -> patients.findByUserId(actor.userId)?.fullName
        Role.DOCTOR -> doctors.findByUserId(actor.userId)?.fullName
        Role.ADMIN -> "Администратор клиники"
    } ?: actor.login

    @Transactional
    fun createPatient(actor: Actor, name: String, birthDate: LocalDate, phone: String, login: String, password: String): Long {
        requireRole(actor, Role.ADMIN)
        validate(name, birthDate, phone)
        val user = accounts.create(login, password, Role.PATIENT)
        val patient = patients.saveAndFlush(Patient(user.id, "МК-" + UUID.randomUUID().toString().take(8).uppercase(), name.trim(), birthDate, phone.trim()))
        log.info("audit action=patient.create actor={} object={} outcome=success", actor.userId, patient.id)
        return patient.id
    }

    @Transactional
    fun updatePatient(actor: Actor, id: Long, name: String, birthDate: LocalDate, phone: String) {
        requireRole(actor, Role.ADMIN)
        validate(name, birthDate, phone)
        val patient = patients.findById(id).orElseGet { missing() }
        patient.fullName = name.trim()
        patient.birthDate = birthDate
        patient.phone = phone.trim()
        log.info("audit action=patient.update actor={} object={} outcome=success", actor.userId, id)
    }

    private fun validate(name: String, birthDate: LocalDate, phone: String) {
        if (name.trim().length !in 2..160) throw BusinessException("Укажите ФИО длиной от 2 до 160 символов.")
        if (birthDate.isAfter(LocalDate.now(clock)) || birthDate.isBefore(LocalDate.of(1900, 1, 1))) throw BusinessException("Проверьте дату рождения.")
        if (!phone.trim().matches(Regex("[-+0-9() ]{7,32}"))) throw BusinessException("Проверьте номер телефона.")
    }
}
