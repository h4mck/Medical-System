package ru.coursework.mis.common

import org.springframework.http.HttpStatus

enum class Role(val title: String) { ADMIN("Администратор"), DOCTOR("Врач"), PATIENT("Пациент") }
data class Actor(val userId: Long, val login: String, val role: Role)
class BusinessException(val publicMessage: String, val status: HttpStatus = HttpStatus.CONFLICT) : RuntimeException(publicMessage)
fun requireRole(actor: Actor, vararg allowed: Role) {
    if (actor.role !in allowed) throw org.springframework.security.access.AccessDeniedException("Недостаточно прав")
}
fun missing(): Nothing = throw BusinessException("Запись не найдена.", HttpStatus.NOT_FOUND)
