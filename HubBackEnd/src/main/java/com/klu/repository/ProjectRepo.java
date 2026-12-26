package com.klu.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.klu.model.Project;
import com.klu.model.ProjectStatus;
import com.klu.dto.AdminProjectResubmissionDto;

@Repository
public interface ProjectRepo extends JpaRepository<Project,Integer>{
    @Query("select p.submission.submissionFingerprint from Project p "
            + "where p.student.studentId = :owner and p.submission.submissionKey = :key")
    java.util.Optional<String> findSubmissionFingerprint(@Param("owner") Long owner, @Param("key") String key);

    @Query("select p.githubUrl from Project p where p.student.studentId = :owner "
            + "and p.status <> com.klu.model.ProjectStatus.REJECTED "
            + "and (p.submission.activeRepository = :repository or p.submission.activeRepository is null)")
    List<String> findRepositoryCandidates(@Param("owner") Long owner, @Param("repository") String repository);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.projectId = :id")
    java.util.Optional<Project> findLockedById(@Param("id") Integer id);

    @Query("select p from Project p where (p.status = com.klu.model.ProjectStatus.PENDING_REVIEW and (p.assignedReviewerId is null or p.assignedReviewerId = :reviewerId)) or (p.status = com.klu.model.ProjectStatus.RESUBMIT and p.assignedReviewerId = :reviewerId)")
    List<Project> findReviewQueue(@Param("reviewerId") Integer reviewerId);

    @Query("""
            select new com.klu.dto.AdminProjectResubmissionDto(
                'SOLO', p.projectId, p.projectName, p.status, p.changesRequestedAt,
                p.resubmittedAt, p.revisionFeedback, s.studentId, s.student_name,
                s.studentEmail, p.assignedReviewerId, u.name, u.mail,
                r.designation, r.department)
            from Project p
            left join p.student s
            left join Reviewer r on r.reviewerId = p.assignedReviewerId
            left join r.user u
            where p.status = com.klu.model.ProjectStatus.RESUBMIT
               or (p.status = com.klu.model.ProjectStatus.PENDING_REVIEW and p.resubmittedAt is not null)
            """)
    List<AdminProjectResubmissionDto> findActiveResubmissions();



    List<Project> findByStudentYear(int year);

    List<Project> findByStudentBranch(String bname);

    List<Project> findByStudentStudentId(long id);

    List<Project> findTop5ByOrderByProjectIdDesc();

    List<Project> findByStudentBranchAndStudentYear(String branch, Integer year);

    List<Project> findByStatus(ProjectStatus status);

    List<Project> findTop5ByStatusOrderByProjectIdDesc(ProjectStatus status);

    List<Project> findByStatusAndStudentYear(ProjectStatus status, int year);

    List<Project> findByStatusAndStudentBranch(ProjectStatus status, String bname);

    List<Project> findByStatusAndStudentBranchAndStudentYear(
            ProjectStatus status, String branch, Integer year);

    List<Project> findByStatusAndChoice(ProjectStatus status, String choice);

    @Query("select distinct p from Project p where p.status = :status and p.student.studentId in :studentIds order by p.projectId desc")
    List<Project> findApprovedProjectsByStudentIds(
            @Param("status") ProjectStatus status,
            @Param("studentIds") List<Long> studentIds);


    long countByStatus(ProjectStatus status);

    @Query("select p.choice, count(p) from Project p where p.status = com.klu.model.ProjectStatus.APPROVED group by p.choice order by count(p) desc")
    List<Object[]> countApprovedByChoice();

    @Modifying
    @Query("update Project p set p.status = :newStatus where p.projectId = :projectId and p.status = :expectedStatus")
    int updateStatusIfPending(@Param("projectId") Integer projectId,
            @Param("newStatus") ProjectStatus newStatus,
            @Param("expectedStatus") ProjectStatus expectedStatus);
}
