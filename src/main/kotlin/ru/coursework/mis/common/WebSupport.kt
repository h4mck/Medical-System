package ru.coursework.mis.common

import jakarta.servlet.RequestDispatcher
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.boot.web.servlet.error.ErrorController
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.Authentication
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.*
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import ru.coursework.mis.registry.RegistryService
import ru.coursework.mis.security.MisPrincipal
import java.time.Clock
import java.time.LocalDate

data class Viewer(val name: String, val role: String, val roleTitle: String, val initials: String)

@ControllerAdvice
class WebSupport(private val registry: RegistryService, private val clock: Clock) {
    private val log = LoggerFactory.getLogger(javaClass)
    @ModelAttribute
    fun common(model: Model, authentication: Authentication?) {
        val principal = authentication?.principal as? MisPrincipal
        if (principal != null) {
            val name = registry.displayName(principal.actor())
            val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
            model.addAttribute("viewer", Viewer(name, principal.role.name, principal.role.title, initials))
        }
        model.addAttribute("today", LocalDate.now(clock))
    }
    @ExceptionHandler(BusinessException::class)
    fun business(error: BusinessException, response: HttpServletResponse, model: Model): String =
        errorPage(error.status.value(), error.publicMessage, response, model)

    @ExceptionHandler(AccessDeniedException::class)
    fun forbidden(error: AccessDeniedException, response: HttpServletResponse, model: Model): String {
        log.info("audit action=access outcome=denied")
        return errorPage(403, "У вас нет доступа к этой записи.", response, model)
    }
    @ExceptionHandler(DataIntegrityViolationException::class)
    fun conflict(error: DataIntegrityViolationException, response: HttpServletResponse, model: Model): String =
        errorPage(409, "Данные уже изменились или такая запись существует. Обновите страницу и попробуйте ещё раз.", response, model)

    @ExceptionHandler(MethodArgumentTypeMismatchException::class, MissingServletRequestParameterException::class)
    fun badInput(error: Exception, response: HttpServletResponse, model: Model): String =
        errorPage(400, "Проверьте параметры запроса и заполнение формы.", response, model)

    private fun errorPage(status: Int, message: String, response: HttpServletResponse, model: Model): String {
        response.status = status
        model.addAttribute("errorCode", status)
        model.addAttribute("errorMessage", message)
        return "error"
    }
}

@Controller
class PageController : ErrorController {
    @GetMapping("/")
    fun home(authentication: Authentication, model: Model): String = when ((authentication.principal as MisPrincipal).role) {
        Role.ADMIN -> "redirect:/patients"
        Role.DOCTOR, Role.PATIENT -> {
            model.addAttribute("page", "home")
            "role-home"
        }
    }
    @GetMapping("/login")
    fun login(authentication: Authentication?): String =
        if (authentication?.principal is MisPrincipal) "redirect:/" else "login"

    @RequestMapping("/forbidden")
    fun forbidden(response: HttpServletResponse, model: Model): String {
        response.status = 403
        model.addAttribute("errorCode", 403)
        model.addAttribute("errorMessage", "У вас нет доступа к этой странице.")
        return "error"
    }
    @RequestMapping("/error")
    fun error(request: HttpServletRequest, model: Model): String {
        val code = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) as? Int ?: 500
        model.addAttribute("errorCode", code)
        model.addAttribute("errorMessage", when (code) {
            404 -> "Страница не найдена. Проверьте адрес или вернитесь в рабочее пространство."
            403 -> "Действие недоступно. Обновите страницу и попробуйте снова."
            else -> "Не удалось выполнить запрос. Попробуйте ещё раз."
        })
        return "error"
    }
}
