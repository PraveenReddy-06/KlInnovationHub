package com.klu.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import com.klu.model.Reviewer;

import jakarta.persistence.LockModeType;

@Repository
public interface ReviewerRepo extends JpaRepository<Reviewer, Integer> {
    Optional<Reviewer> findByUserMail(String mail);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Reviewer> findLockedByReviewerId(Integer reviewerId);

    List<Reviewer> findByChoice1OrChoice2OrChoice3(String choice1, String choice2, String choice3);
}
