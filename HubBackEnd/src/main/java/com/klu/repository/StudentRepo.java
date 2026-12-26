package com.klu.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.klu.model.Student;

import jakarta.persistence.LockModeType;

@Repository
public interface StudentRepo extends JpaRepository<Student,Long>{

    Student findByStudentEmail(String studentEmail);

    List<Student> findByInterestedDomain(String interestedDomain);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Student> findLockedByStudentId(Long studentId);

    @Modifying
    @Query("update Student s set s.lastProjectSubmissionAt = :now where s.studentId = :id "
            + "and (s.lastProjectSubmissionAt is null or s.lastProjectSubmissionAt <= :cutoff)")
    int claimSubmission(@Param("id") Long id, @Param("now") LocalDateTime now,
                        @Param("cutoff") LocalDateTime cutoff);

    @Query("select s.lastProjectSubmissionAt from Student s where s.studentId = :id")
    LocalDateTime lastSubmissionTime(@Param("id") Long id);
}
