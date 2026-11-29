package ru.coursework.mis.records

import jakarta.persistence.*
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import ru.coursework.mis.appointments.Appointment
import java.time.Instant

@Entity
@Table(name = "visit_records")
class VisitRecord(
    @OneToOne(fetch = FetchType.LAZY) @JoinColumn(name = "appointment_id", nullable = false, unique = true) var appointment: Appointment,
    @Column(nullable = false, columnDefinition = "text") var complaints: String,
    @Column(nullable = false, columnDefinition = "text") var conclusion: String,
    @Column(nullable = false, columnDefinition = "text") var recommendations: String,
    @Column(name = "created_at", nullable = false) var createdAt: Instant,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

interface VisitRecordRepository : JpaRepository<VisitRecord, Long> {
    @EntityGraph(attributePaths = ["appointment", "appointment.slot", "appointment.slot.doctor"])
    @Query("select r from VisitRecord r where r.appointment.patient.id = :patientId order by r.appointment.slot.startsAt desc")
    fun history(@Param("patientId") patientId: Long): List<VisitRecord>
}
