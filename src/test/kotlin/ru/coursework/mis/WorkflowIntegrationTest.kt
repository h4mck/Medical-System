package ru.coursework.mis

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import ru.coursework.mis.access.*
import ru.coursework.mis.appointments.*
import ru.coursework.mis.common.*
import ru.coursework.mis.records.*
import ru.coursework.mis.registry.*
import ru.coursework.mis.security.MisPrincipal
import java.time.*
import java.util.concurrent.*

@SpringBootTest(properties = ["app.demo.enabled=false"])
@AutoConfigureMockMvc
class WorkflowIntegrationTest @Autowired constructor(
    private val mvc: MockMvc,
    private val jdbc: JdbcTemplate,
    private val accounts: UserService,
    private val users: UserRepository,
    private val patients: PatientRepository,
    private val doctors: DoctorRepository,
    private val slots: SlotRepository,
    private val bookings: AppointmentRepository,
    private val records: VisitRecordRepository,
    private val registry: RegistryService,
    private val appointments: AppointmentService,
    private val visits: VisitRecordService,
    private val clock: Clock,
) {
    private lateinit var admin: Actor
    private lateinit var patientActor: Actor
    private lateinit var patientActor2: Actor
    private lateinit var doctorActor: Actor
    private lateinit var doctorActor2: Actor
    private lateinit var patient: Patient
    private lateinit var patient2: Patient
    private lateinit var doctor: Doctor
    private lateinit var doctor2: Doctor
    private lateinit var future: AppointmentSlot
    private lateinit var future2: AppointmentSlot
    private lateinit var past: AppointmentSlot
    private val password = "TestPassword2026!"

    @BeforeEach
    fun fixture() {
        jdbc.execute("TRUNCATE visit_records, appointments, appointment_slots, patients, doctors, users RESTART IDENTITY CASCADE")
        fun account(login: String, role: Role): Actor {
            val saved = accounts.create(login, password, role)
            return Actor(saved.id, saved.login, saved.role)
        }
        admin = account("admin", Role.ADMIN)
        patientActor = account("patient", Role.PATIENT)
        patientActor2 = account("patient2", Role.PATIENT)
        doctorActor = account("doctor", Role.DOCTOR)
        doctorActor2 = account("doctor2", Role.DOCTOR)
        patient = patients.saveAndFlush(Patient(patientActor.userId, "МК-TEST-1", "Пациент Первый", LocalDate.of(1990, 1, 1), "+79991234567"))
        patient2 = patients.saveAndFlush(Patient(patientActor2.userId, "МК-TEST-2", "Пациент Второй", LocalDate.of(1991, 2, 2), "+79997654321"))
        doctor = doctors.saveAndFlush(Doctor(doctorActor.userId, "Врач Первый", "Терапевт"))
        doctor2 = doctors.saveAndFlush(Doctor(doctorActor2.userId, "Врач Второй", "Кардиолог"))
        val day = LocalDate.now(clock)
        future = slots.saveAndFlush(AppointmentSlot(doctor, day.plusDays(2).atTime(10, 0).atZone(clock.zone).toInstant()))
        future2 = slots.saveAndFlush(AppointmentSlot(doctor2, day.plusDays(2).atTime(11, 0).atZone(clock.zone).toInstant()))
        past = slots.saveAndFlush(AppointmentSlot(doctor, day.minusDays(1).atTime(10, 0).atZone(clock.zone).toInstant()))
    }

    private fun identity(actor: Actor) = user(MisPrincipal(actor.userId, actor.login, "", actor.role))
    private fun pastAppointment() = bookings.saveAndFlush(Appointment(past, patient, admin.userId, clock.instant().minusSeconds(172800)))

    @Test
    fun `form login accepts valid password and rejects wrong credentials`() {
        mvc.perform(get("/patients")).andExpect(status().is3xxRedirection)
        mvc.perform(formLogin().user("patient").password(password)).andExpect(status().is3xxRedirection).andExpect(redirectedUrl("/"))
        mvc.perform(formLogin().user("patient").password("wrong-password")).andExpect(redirectedUrl("/login?error"))
    }

    @Test
    fun `patient booking ignores forged patient identifier`() {
        mvc.perform(post("/appointments").with(identity(patientActor)).with(csrf())
            .param("slotId", future.id.toString()).param("patientId", patient2.id.toString()))
            .andExpect(redirectedUrl("/my/appointments"))
        assertThat(bookings.findAll().single().patient.id).isEqualTo(patient.id)
    }

    @Test
    fun `patient cannot see or cancel another patient's booking`() {
        val id = appointments.book(patientActor2, future.id)
        val html = mvc.perform(get("/my/appointments").with(identity(patientActor))).andExpect(status().isOk).andReturn().response.contentAsString
        assertThat(html).doesNotContain("/appointments/$id/cancel")
        mvc.perform(post("/appointments/$id/cancel").with(identity(patientActor)).with(csrf())).andExpect(status().isForbidden)
        assertThat(bookings.findById(id).orElseThrow().status).isEqualTo(AppointmentStatus.BOOKED)
        mvc.perform(get("/patients/" + patient2.id).with(identity(patientActor))).andExpect(status().isForbidden)
    }

    @Test
    fun `missing csrf and wrong route roles are rejected`() {
        mvc.perform(post("/appointments").with(identity(patientActor)).param("slotId", future.id.toString())).andExpect(status().isForbidden)
        mvc.perform(get("/patients").with(identity(patientActor))).andExpect(status().isForbidden)
        mvc.perform(get("/doctor/appointments").with(identity(admin))).andExpect(status().isForbidden)
        mvc.perform(post("/schedule/slots").with(identity(patientActor)).with(csrf())).andExpect(status().isForbidden)
    }

    @Test
    fun `cancellation preserves history and makes slot available again`() {
        val first = appointments.book(patientActor, future.id)
        appointments.cancel(patientActor, first)
        val second = appointments.book(patientActor2, future.id)
        assertThat(bookings.count()).isEqualTo(2)
        assertThat(bookings.findById(first).orElseThrow().status).isEqualTo(AppointmentStatus.CANCELLED)
        assertThat(bookings.findById(second).orElseThrow().status).isEqualTo(AppointmentStatus.BOOKED)
    }

    @Test
    fun `parallel requests cannot double book a slot`() {
        val executor = Executors.newFixedThreadPool(2)
        try {
            val ready = CountDownLatch(2)
            val go = CountDownLatch(1)
            val tasks = listOf(patientActor, patientActor2).map { actor ->
                executor.submit(Callable {
                    ready.countDown()
                    check(go.await(10, TimeUnit.SECONDS))
                    runCatching { appointments.book(actor, future.id) }
                })
            }
            check(ready.await(10, TimeUnit.SECONDS))
            go.countDown()
            val results = tasks.map { it.get(20, TimeUnit.SECONDS) }
            assertThat(results.count { it.isSuccess }).isEqualTo(1)
            assertThat(results.single { it.isFailure }.exceptionOrNull()).isInstanceOf(BusinessException::class.java)
            assertThat(bookings.count()).isEqualTo(1)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `database index rejects a second non cancelled booking even without service lock`() {
        appointments.book(patientActor, future.id)
        assertThrows<DataIntegrityViolationException> {
            bookings.saveAndFlush(Appointment(future, patient2, admin.userId, clock.instant()))
        }
        assertThat(bookings.count()).isEqualTo(1)
    }

    @Test
    fun `past booking and non aligned slot are rejected`() {
        assertThrows<BusinessException> { appointments.book(patientActor, past.id) }
        assertThrows<BusinessException> { appointments.createSlot(admin, doctor.id, LocalDate.now(clock).plusDays(3), LocalTime.of(10, 15)) }
        assertThat(bookings.count()).isZero()
    }

    @Test
    fun `only assigned doctor can finish a started appointment`() {
        val booking = pastAppointment()
        assertThrows<AccessDeniedException> { visits.complete(doctorActor2, booking.id, "Жалобы", "Заключение", "Рекомендации") }
        assertThrows<BusinessException> {
            val next = appointments.book(patientActor, future.id)
            visits.complete(doctorActor, next, "Жалобы", "Заключение", "Рекомендации")
        }
        visits.complete(doctorActor, booking.id, "Жалобы", "Заключение", "Рекомендации")
        assertThat(bookings.findById(booking.id).orElseThrow().status).isEqualTo(AppointmentStatus.COMPLETED)
        assertThat(records.count()).isEqualTo(1)
        assertThrows<BusinessException> { visits.complete(doctorActor, booking.id, "Жалобы", "Заключение", "Рекомендации") }
        assertThrows<BusinessException> { appointments.cancel(admin, booking.id) }
    }

    @Test
    fun `failed record write rolls back appointment status`() {
        val booking = pastAppointment()
        jdbc.execute("ALTER TABLE visit_records ADD CONSTRAINT fail_record_test CHECK (conclusion <> 'FAIL_WRITE')")
        try {
            assertThrows<DataIntegrityViolationException> { visits.complete(doctorActor, booking.id, "Жалобы", "FAIL_WRITE", "Рекомендации") }
            assertThat(bookings.findById(booking.id).orElseThrow().status).isEqualTo(AppointmentStatus.BOOKED)
            assertThat(records.count()).isZero()
        } finally {
            jdbc.execute("ALTER TABLE visit_records DROP CONSTRAINT fail_record_test")
        }
    }

    @Test
    fun `patient and account creation is atomic if profile insert fails`() {
        val userCount = users.count()
        jdbc.execute("ALTER TABLE patients ADD CONSTRAINT fail_patient_test CHECK (full_name <> 'FAIL_PATIENT')")
        try {
            assertThrows<DataIntegrityViolationException> {
                registry.createPatient(admin, "FAIL_PATIENT", LocalDate.of(2000, 1, 1), "+79990000000", "newpatient", password)
            }
            assertThat(users.count()).isEqualTo(userCount)
            assertThat(users.findByLogin("newpatient")).isNull()
        } finally {
            jdbc.execute("ALTER TABLE patients DROP CONSTRAINT fail_patient_test")
        }
    }

    @Test
    fun `administrator never receives medical texts and unassigned doctor cannot access card`() {
        val booking = pastAppointment()
        visits.complete(doctorActor, booking.id, "PRIVATE_COMPLAINT", "PRIVATE_CONCLUSION", "PRIVATE_PLAN")
        val adminHtml = mvc.perform(get("/patients/" + patient.id).with(identity(admin))).andExpect(status().isOk).andReturn().response.contentAsString
        assertThat(adminHtml).doesNotContain("PRIVATE_COMPLAINT", "PRIVATE_CONCLUSION", "PRIVATE_PLAN", "История приёмов")
        mvc.perform(get("/patients/" + patient.id).with(identity(doctorActor2))).andExpect(status().isForbidden)
        val doctorHtml = mvc.perform(get("/patients/" + patient.id).with(identity(doctorActor))).andExpect(status().isOk).andReturn().response.contentAsString
        assertThat(doctorHtml).contains("PRIVATE_CONCLUSION")
    }

    @Test
    fun `all role pages render against real database`() {
        val appointment = pastAppointment()
        val day = future.startsAt.atZone(clock.zone).toLocalDate().toString()
        mvc.perform(get("/login")).andExpect(status().isOk)
        mvc.perform(get("/patients").with(identity(admin))).andExpect(status().isOk)
        mvc.perform(get("/schedule").param("date", day).with(identity(admin))).andExpect(status().isOk)
        mvc.perform(get("/schedule").param("date", day).with(identity(patientActor))).andExpect(status().isOk)
        mvc.perform(get("/my/appointments").with(identity(patientActor))).andExpect(status().isOk)
        mvc.perform(get("/doctor/appointments").with(identity(doctorActor))).andExpect(status().isOk)
        mvc.perform(get("/patients/" + patient.id).with(identity(admin))).andExpect(status().isOk)
        mvc.perform(get("/appointments/" + appointment.id + "/record/new").with(identity(doctorActor))).andExpect(status().isOk)
        mvc.perform(get("/unknown-page").with(identity(admin))).andExpect(status().isNotFound)
    }

    @Test
    fun `administrator creates patient through validated form and patient can login`() {
        mvc.perform(post("/patients").with(identity(admin)).with(csrf())
            .param("fullName", "Новый Пациент").param("birthDate", "2000-01-02")
            .param("phone", "+79991234567").param("login", "  New.Patient  ").param("password", password))
            .andExpect(status().is3xxRedirection)
        assertThat(users.findByLogin("new.patient")?.role).isEqualTo(Role.PATIENT)
        mvc.perform(formLogin().user("new.patient").password(password)).andExpect(redirectedUrl("/"))
    }

    @Test
    fun `invalid patient form reports error without creating account or echoing password`() {
        val count = users.count()
        val html = mvc.perform(post("/patients").with(identity(admin)).with(csrf())
            .param("fullName", "").param("birthDate", "2000-01-02").param("phone", "+79991234567")
            .param("login", "validlogin").param("password", "DontEchoThisSecret!"))
            .andExpect(status().isOk).andReturn().response.contentAsString
        assertThat(users.count()).isEqualTo(count)
        assertThat(html).doesNotContain("DontEchoThisSecret!")
    }

    @Test
    fun `administrator updates patient and searches by updated name`() {
        mvc.perform(post("/patients/" + patient.id).with(identity(admin)).with(csrf())
            .param("fullName", "Обновлённый Пациент").param("birthDate", "1990-01-01").param("phone", "+79990001122"))
            .andExpect(redirectedUrl("/patients/" + patient.id))
        assertThat(patients.findById(patient.id).orElseThrow().phone).isEqualTo("+79990001122")
        val html = mvc.perform(get("/patients").with(identity(admin)).param("q", "Обновлённый"))
            .andExpect(status().isOk).andReturn().response.contentAsString
        assertThat(html).contains("Обновлённый Пациент").doesNotContain("Пациент Второй")
    }

    @Test
    fun `administrator publishes aligned slot through form and patient sees it`() {
        val day = LocalDate.now(clock).plusDays(3).toString()
        mvc.perform(post("/schedule/slots").with(identity(admin)).with(csrf())
            .param("doctorId", doctor.id.toString()).param("date", day).param("time", "09:30"))
            .andExpect(status().is3xxRedirection)
        val html = mvc.perform(get("/schedule").with(identity(patientActor)).param("date", day).param("doctorId", doctor.id.toString()))
            .andExpect(status().isOk).andReturn().response.contentAsString
        assertThat(html).contains("09:30", "Записаться")
        assertThat(slots.count()).isEqualTo(4)
    }
}
