package ru.coursework.mis

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.beans.factory.annotation.Value
import java.time.Clock
import java.time.ZoneId

@SpringBootApplication
class MisApplication {
    @Bean
    fun clinicClock(@Value("\${app.zone}") zone: String): Clock = Clock.system(ZoneId.of(zone))
}

fun main(args: Array<String>) {
    runApplication<MisApplication>(*args)
}
