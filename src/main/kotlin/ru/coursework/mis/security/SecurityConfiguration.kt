package ru.coursework.mis.security

import jakarta.servlet.DispatcherType
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.event.EventListener
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent
import org.springframework.security.authentication.event.AuthenticationSuccessEvent
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.*
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.stereotype.Component
import ru.coursework.mis.access.UserRepository
import ru.coursework.mis.common.*
import java.util.Locale

class MisPrincipal(val id: Long, private val login: String, private val hash: String, val role: Role) : UserDetails {
    override fun getUsername(): String = login
    override fun getPassword(): String = hash
    override fun getAuthorities(): Collection<GrantedAuthority> = listOf(SimpleGrantedAuthority("ROLE_" + role.name))
    fun actor() = Actor(id, login, role)
}

@Configuration
class SecurityConfiguration {
    @Bean fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()
    @Bean fun userDetailsService(users: UserRepository) = UserDetailsService { login ->
        val user = users.findByLogin(login.trim().lowercase(Locale.ROOT)) ?: throw UsernameNotFoundException("Пользователь не найден")
        MisPrincipal(user.id, user.login, user.passwordHash, user.role)
    }
    @Bean fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        http.authorizeHttpRequests {
            it.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/login", "/css/**", "/favicon.svg", "/actuator/health", "/error").permitAll()
                .requestMatchers("/my/**").hasRole("PATIENT")
                .requestMatchers("/doctor/**", "/appointments/*/record", "/appointments/*/record/new").hasRole("DOCTOR")
                .requestMatchers("/patients").hasRole("ADMIN")
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/patients/*", "/schedule/slots").hasRole("ADMIN")
                .requestMatchers("/patients/*").hasAnyRole("ADMIN", "DOCTOR")
                .requestMatchers("/schedule", "/appointments", "/appointments/*/cancel").hasAnyRole("ADMIN", "PATIENT")
                .anyRequest().authenticated()
        }
        http.formLogin { it.loginPage("/login").defaultSuccessUrl("/", true).failureUrl("/login?error").permitAll() }
        http.logout { it.logoutSuccessUrl("/login?logout").invalidateHttpSession(true).deleteCookies("JSESSIONID") }
        http.exceptionHandling { it.accessDeniedPage("/forbidden") }
        return http.build()
    }
}

@Component
class AuthenticationAudit {
    private val log = LoggerFactory.getLogger(javaClass)
    @EventListener fun success(event: AuthenticationSuccessEvent) {
        val user = event.authentication.principal as? MisPrincipal ?: return
        log.info("audit action=login actor={} outcome=success", user.id)
    }
    @EventListener fun failure(event: AbstractAuthenticationFailureEvent) {
        log.info("audit action=login actor=unknown outcome=denied")
    }
}
