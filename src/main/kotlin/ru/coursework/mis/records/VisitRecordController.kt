package ru.coursework.mis.records

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.validation.BindingResult
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import ru.coursework.mis.appointments.AppointmentService
import ru.coursework.mis.common.BusinessException
import ru.coursework.mis.security.MisPrincipal

class RecordForm {
    @field:NotBlank(message = "Укажите жалобы") @field:Size(min = 2, max = 4000, message = "От 2 до 4000 символов") var complaints: String = ""
    @field:NotBlank(message = "Укажите заключение") @field:Size(min = 2, max = 4000, message = "От 2 до 4000 символов") var conclusion: String = ""
    @field:NotBlank(message = "Укажите рекомендации") @field:Size(min = 2, max = 4000, message = "От 2 до 4000 символов") var recommendations: String = ""
}

@Controller
class VisitRecordController(private val appointments: AppointmentService, private val records: VisitRecordService) {
    @GetMapping("/appointments/{id}/record/new")
    fun form(@AuthenticationPrincipal user: MisPrincipal, @PathVariable id: Long, model: Model): String {
        model.addAttribute("recordForm", RecordForm())
        return page(user, id, model)
    }
    @PostMapping("/appointments/{id}/record")
    fun save(@AuthenticationPrincipal user: MisPrincipal, @PathVariable id: Long, @Valid @ModelAttribute("recordForm") form: RecordForm,
             binding: BindingResult, model: Model, flash: RedirectAttributes): String {
        val appointment = appointments.appointmentForRecord(user.actor(), id)
        if (binding.hasErrors()) return page(user, id, model)
        try {
            records.complete(user.actor(), id, form.complaints, form.conclusion, form.recommendations)
        } catch (error: BusinessException) {
            binding.reject("record", error.publicMessage)
            return page(user, id, model)
        }
        flash.addFlashAttribute("success", "Результат сохранён. Приём завершён.")
        return "redirect:/patients/" + appointment.patientId
    }
    private fun page(user: MisPrincipal, id: Long, model: Model): String {
        model.addAttribute("appointment", appointments.appointmentForRecord(user.actor(), id))
        model.addAttribute("page", "doctor")
        return "record-form"
    }
}
