package ru.coursework.mis.appointments

import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.validation.BindingResult
import org.springframework.web.bind.annotation.*
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import ru.coursework.mis.common.*
import ru.coursework.mis.registry.RegistryService
import ru.coursework.mis.security.MisPrincipal
import java.time.LocalDate
import java.time.LocalTime

class SlotForm {
    @field:NotNull(message = "Выберите врача") @field:Positive var doctorId: Long? = null
    @field:NotNull(message = "Укажите дату") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) var date: LocalDate? = null
    @field:NotNull(message = "Укажите время") @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) var time: LocalTime? = null
}

@Controller
class AppointmentController(private val service: AppointmentService, private val registry: RegistryService) {
    @GetMapping("/schedule")
    fun schedule(@AuthenticationPrincipal user: MisPrincipal, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?,
                 @RequestParam(required = false) doctorId: Long?, model: Model): String {
        val day = date ?: service.today()
        model.addAttribute("slotForm", SlotForm().apply { this.date = day; this.time = LocalTime.of(9, 0); this.doctorId = doctorId })
        return schedulePage(user, day, doctorId, model)
    }
    @PostMapping("/schedule/slots")
    fun addSlot(@AuthenticationPrincipal user: MisPrincipal, @Valid @ModelAttribute("slotForm") form: SlotForm,
                binding: BindingResult, model: Model, flash: RedirectAttributes): String {
        requireRole(user.actor(), Role.ADMIN)
        val day = form.date ?: service.today()
        if (binding.hasErrors()) return schedulePage(user, day, null, model)
        try {
            service.createSlot(user.actor(), form.doctorId!!, form.date!!, form.time!!)
        } catch (error: BusinessException) {
            binding.reject("slot", error.publicMessage)
            return schedulePage(user, day, null, model)
        }
        flash.addFlashAttribute("success", "Свободный интервал добавлен.")
        return "redirect:/schedule?date=$day&doctorId=" + form.doctorId
    }
    @PostMapping("/appointments")
    fun book(@AuthenticationPrincipal user: MisPrincipal, @RequestParam slotId: Long, @RequestParam(required = false) patientId: Long?,
             flash: RedirectAttributes): String {
        service.book(user.actor(), slotId, patientId)
        flash.addFlashAttribute("success", "Запись на приём подтверждена.")
        return if (user.role == Role.ADMIN) "redirect:/patients/$patientId" else "redirect:/my/appointments"
    }
    @PostMapping("/appointments/{id}/cancel")
    fun cancel(@AuthenticationPrincipal user: MisPrincipal, @PathVariable id: Long, flash: RedirectAttributes): String {
        val patientId = service.cancel(user.actor(), id)
        flash.addFlashAttribute("success", "Запись отменена. Время снова доступно.")
        return if (user.role == Role.ADMIN) "redirect:/patients/$patientId" else "redirect:/my/appointments"
    }
    @GetMapping("/my/appointments")
    fun own(@AuthenticationPrincipal user: MisPrincipal, model: Model): String {
        val appointments = service.ownAppointments(user.actor())
        model.addAttribute("appointments", appointments)
        model.addAttribute("upcomingCount", appointments.count { it.cancellable })
        model.addAttribute("completedCount", appointments.count { it.status == AppointmentStatus.COMPLETED })
        model.addAttribute("page", "my")
        return "my-appointments"
    }
    @GetMapping("/doctor/appointments")
    fun doctor(@AuthenticationPrincipal user: MisPrincipal, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?, model: Model): String {
        val day = date ?: service.today()
        model.addAttribute("appointments", service.doctorAppointments(user.actor(), day))
        model.addAttribute("selectedDate", day)
        model.addAttribute("page", "doctor")
        return "doctor-appointments"
    }
    private fun schedulePage(user: MisPrincipal, day: LocalDate, doctorId: Long?, model: Model): String {
        val slots = service.schedule(user.actor(), day, doctorId)
        model.addAttribute("slots", slots)
        model.addAttribute("availableCount", slots.count { it.available })
        model.addAttribute("doctors", registry.doctors())
        if (user.role == Role.ADMIN) model.addAttribute("patients", registry.listPatients(user.actor()))
        model.addAttribute("selectedDate", day)
        model.addAttribute("selectedDoctorId", doctorId)
        model.addAttribute("page", "schedule")
        return "schedule"
    }
}
