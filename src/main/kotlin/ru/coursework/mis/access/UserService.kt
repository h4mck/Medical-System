package ru.coursework.mis.access

import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import ru.coursework.mis.common.BusinessException
import ru.coursework.mis.common.Role
import java.util.Locale

@Service
class UserService(private val users: UserRepository, private val encoder: PasswordEncoder) {
    @Transactional
    fun create(login: String, password: String, role: Role): UserAccount {
        val normalized = login.trim().lowercase(Locale.ROOT)
        if (!normalized.matches(Regex("[a-z0-9._-]{3,64}"))) {
            throw BusinessException("Логин: от 3 до 64 латинских букв, цифр, точек, дефисов или подчёркиваний.")
        }
        if (password.length !in 8..72 || password.toByteArray(Charsets.UTF_8).size > 72) {
            throw BusinessException("Пароль должен содержать от 8 до 72 символов и занимать не более 72 байт.")
        }
        if (users.existsByLogin(normalized)) throw BusinessException("Такой логин уже используется.")
        return users.saveAndFlush(UserAccount(normalized, encoder.encode(password), role))
    }
}
