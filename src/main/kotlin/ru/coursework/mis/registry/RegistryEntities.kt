package ru.coursework.mis.registry

import jakarta.persistence.*
import org.springframework.data.jpa.repository.JpaRepository
import java.time.LocalDate

@Entity
@Table(name = "patients")
class Patient(
    @Column(name = "user_id", nullable = false, unique = true) var userId: Long,
    @Column(name = "medical_record_number", nullable = false, unique = true, length = 32) var medicalRecordNumber: String,
    @Column(name = "full_name", nullable = false, length = 160) var fullName: String,
    @Column(name = "birth_date", nullable = false) var birthDate: LocalDate,
    @Column(nullable = false, length = 32) var phone: String,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

@Entity
@Table(name = "doctors")
class Doctor(
    @Column(name = "user_id", nullable = false, unique = true) var userId: Long,
    @Column(name = "full_name", nullable = false, length = 160) var fullName: String,
    @Column(nullable = false, length = 100) var specialty: String,
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long = 0,
)

interface PatientRepository : JpaRepository<Patient, Long> {
    fun findByUserId(userId: Long): Patient?
    fun findByFullNameContainingIgnoreCaseOrderByFullNameAsc(name: String): List<Patient>
    fun findAllByOrderByFullNameAsc(): List<Patient>
}
interface DoctorRepository : JpaRepository<Doctor, Long> {
    fun findByUserId(userId: Long): Doctor?
    fun findAllByOrderByFullNameAsc(): List<Doctor>
}
