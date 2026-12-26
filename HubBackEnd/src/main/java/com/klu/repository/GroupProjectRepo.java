package com.klu.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.klu.model.GroupProject;
import com.klu.model.ProjectStatus;
import com.klu.dto.AdminProjectResubmissionDto;

@Repository
public interface GroupProjectRepo extends JpaRepository<GroupProject,Integer>{
    @Query("select p.submission.submissionFingerprint from GroupProject p "
            + "where p.teamLead.studentId = :owner and p.submission.submissionKey = :key")
    java.util.Optional<String> findSubmissionFingerprint(@Param("owner") Long owner, @Param("key") String key);

    @Query("select p.githubUrl from GroupProject p where p.teamLead.studentId = :owner "
            + "and p.status <> com.klu.model.ProjectStatus.REJECTED "
            + "and (p.submission.activeRepository = :repository or p.submission.activeRepository is null)")
    List<String> findRepositoryCandidates(@Param("owner") Long owner, @Param("repository") String repository);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from GroupProject p where p.groupProjectId = :id")
    java.util.Optional<GroupProject> findLockedById(@Param("id") Integer id);

    @Query("select p from GroupProject p where (p.status = com.klu.model.ProjectStatus.PENDING_REVIEW and (p.assignedReviewerId is null or p.assignedReviewerId = :reviewerId)) or (p.status = com.klu.model.ProjectStatus.RESUBMIT and p.assignedReviewerId = :reviewerId)")
    List<GroupProject> findReviewQueue(@Param("reviewerId") Integer reviewerId);

    @Query("""
            select new com.klu.dto.AdminProjectResubmissionDto(
                'GROUP', p.groupProjectId, p.project_name, p.status, p.changesRequestedAt,
                p.resubmittedAt, p.revisionFeedback, s.studentId, s.student_name,
                s.studentEmail, p.assignedReviewerId, u.name, u.mail,
                r.designation, r.department)
            from GroupProject p
            left join p.teamLead s
            left join Reviewer r on r.reviewerId = p.assignedReviewerId
            left join r.user u
            where p.status = com.klu.model.ProjectStatus.RESUBMIT
               or (p.status = com.klu.model.ProjectStatus.PENDING_REVIEW and p.resubmittedAt is not null)
            """)
    List<AdminProjectResubmissionDto> findActiveResubmissions();



    List<GroupProject> findTop5ByOrderByGroupProjectIdDesc();

    List<GroupProject> findByTeamLead_Year(Integer year);

    List<GroupProject> findByTeamLead_Branch(String branch);

    List<GroupProject> findByTeamLead_BranchAndTeamLead_Year(String branch, Integer year);

    List<GroupProject> findByTeamLead_StudentId(Long id);

    List<GroupProject> findByStatus(ProjectStatus status);

    List<GroupProject> findTop5ByStatusOrderByGroupProjectIdDesc(ProjectStatus status);

    List<GroupProject> findByStatusAndTeamLead_Year(ProjectStatus status, Integer year);

    List<GroupProject> findByStatusAndTeamLead_Branch(ProjectStatus status, String branch);

    List<GroupProject> findByStatusAndTeamLead_BranchAndTeamLead_Year(
            ProjectStatus status, String branch, Integer year);

    List<GroupProject> findByStatusAndChoice(ProjectStatus status, String choice);

    @Query("""
            select distinct p
            from GroupProject p
            left join p.studentList s
            where p.status = :status
              and (
                  p.teamLead.studentId in :studentIds
                  or s.studentId in :studentIds
              )
            order by p.groupProjectId desc
            """)
    List<GroupProject> findApprovedGroupProjectsByStudentIds(
            @Param("status") ProjectStatus status,
            @Param("studentIds") List<Long> studentIds);


    long countByStatus(ProjectStatus status);

    @Query("select p.choice, count(p) from GroupProject p where p.status = com.klu.model.ProjectStatus.APPROVED group by p.choice order by count(p) desc")
    List<Object[]> countApprovedByChoice();

    @Modifying
    @Query("update GroupProject p set p.status = :newStatus where p.groupProjectId = :groupProjectId and p.status = :expectedStatus")
    int updateStatusIfPending(@Param("groupProjectId") Integer groupProjectId,
            @Param("newStatus") ProjectStatus newStatus,
            @Param("expectedStatus") ProjectStatus expectedStatus);
}
