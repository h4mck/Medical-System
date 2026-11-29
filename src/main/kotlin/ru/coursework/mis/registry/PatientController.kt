package ru.coursework.mis.registry

import jakarta.validation.Valid
import jakarta.validation.constraints.*
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.validation.BindingResult
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import ru.coursework.mis.appointments.AppointmentService
import ru.coursework.mis.common.BusinessException
import ru.coursework.mis.common.Role
import ru.coursework.mis.records.VisitRecordService
import ru.coursework.mis.security.MisPrincipal
import java.time.LocalDate

class PatientForm {
    @field:NotBlank(message = "Укажите ФИО") @field:Size(min = 2, max = 160, message = "От 2 до 160 символов")
    var fullName: String = ""
    @field:NotNull(message = "Укажите дату рождения") @field:PastOrPresent(message = "Дата не может быть в будущем")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) var birthDate: LocalDate? = null
    @field:NotBlank(message = "Укажите телефон") @field:Size(max = 32, message = "Не более 32 символов")
    var phone: String = ""
    @field:NotBlank(message = "Укажите логин") @field:Size(min = 3, max = 64, message = "От 3 до 64 символов")
    var login: String = ""
    @field:Size(min = 8, max = 72, message = "От 8 до 72 символов") var password: String = ""
}

class PatientEditForm {
    @field:NotBlank(message = "Укажите ФИО") @field:Size(min = 2, max = 160, message = "От 2 до 160 символов") var fullName: String = ""
    @field:NotNull(message = "Укажите дату рождения") @field:PastOrPresent(message = "Дата не может быть в будущем")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) var birthDate: LocalDate? = null
    @field:NotBlank(message = "Укажите телефон") @field:Size(max = 32, message = "Не более 32 символов") var phone: String = ""
}

@Controller
class PatientController(private val registry: RegistryService, private val appointments: AppointmentService, private val records: VisitRecordService) {
    @GetMapping("/patients")
    fun patients(@AuthenticationPrincipal user: MisPrincipal, @RequestParam(defaultValue = "") q: String, model: Model): String {
        model.addAttribute("patientForm", PatientForm())
        return patientsPage(user, q, model)
    }
    @PostMapping("/patients")
    fun create(@AuthenticationPrincipal user: MisPrincipal, @Valid @ModelAttribute("patientForm") form: PatientForm,
               binding: BindingResult, model: Model, flash: RedirectAttributes): String {
        if (binding.hasErrors()) return patientsPage(user, "", model)
        try {
            val id = registry.createPatient(user.actor(), form.fullName, form.birthDate!!, form.phone, form.login, form.password)
            flash.addFlashAttribute("success", "Пациент добавлен. Учётная запись готова к входу.")
            return "redirect:/patients/$id"
        } catch (error: BusinessException) {
            binding.reject("patient", error.publicMessage)
            return patientsPage(user, "", model)
        }
    }
    @GetMapping("/patients/{id}")
    fun card(@AuthenticationPrincipal user: MisPrincipal, @PathVariable id: Long, model: Model): String {
        val patient = appointments.patientCard(user.actor(), id)
        model.addAttribute("editForm", PatientEditForm().apply { fullName = patient.fullName; birthDate = patient.birthDate; phone = patient.phone })
        return cardPage(user, id, model)
    }
    @PostMapping("/patients/{id}")
    fun update(@AuthenticationPrincipal user: MisPrincipal, @PathVariable id: Long,
               @Valid @ModelAttribute("editForm") form: PatientEditForm, binding: BindingResult, model: Model, flash: RedirectAttributes): String {
        if (binding.hasErrors()) return cardPage(user, id, model)
        try {
            registry.updatePatient(user.actor(), id, form.fullName, form.birthDate!!, form.phone)
        } catch (error: BusinessException) {
            binding.reject("patient", error.publicMessage)
            return cardPage(user, id, model)
        }
        flash.addFlashAttribute("success", "Данные пациента сохранены.")
        return "redirect:/patients/$id"
    }
    private fun patientsPage(user: MisPrincipal, q: String, model: Model): String {
        model.addAttribute("patients", registry.listPatients(user.actor(), q))
        model.addAttribute("query", q)
        model.addAttribute("page", "patients")
        return "patients"
    }
    private fun cardPage(user: MisPrincipal, id: Long, model: Model): String {
        model.addAttribute("patient", appointments.patientCard(user.actor(), id))
        model.addAttribute("appointments", appointments.patientAppointments(user.actor(), id))
        if (user.role == Role.DOCTOR) model.addAttribute("records", records.history(user.actor(), id))
        model.addAttribute("page", if (user.role == Role.ADMIN) "patients" else "doctor")
        return "patient-card"
    }
}
