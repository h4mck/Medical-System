package ru.coursework.mis.access

import jakarta.persistence.*
import org.springframework.data.jpa.repository.JpaRepository
import ru.coursework.mis.common.Role

@Entity
@Table(name = "users")
class UserAccount(
    @Column(nullable = false, unique = true, length = 64) var login: String,
    @Column(name = "password_hash", nullable = false, length = 100) var passwordHash: String,
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) var role: Role,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

interface UserRepository : JpaRepository<UserAccount, Long> {
    fun findByLogin(login: String): UserAccount?
    fun existsByLogin(login: String): Boolean
}
