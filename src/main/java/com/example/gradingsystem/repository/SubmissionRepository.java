package com.example.gradingsystem.repository;

import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.model.SubmissionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    List<Submission> findByStudentIdOrderBySubmittedAtDesc(Long studentId);
    Page<Submission> findByStudent_IdOrderBySubmittedAtDesc(Long studentId, Pageable pageable);
    List<Submission> findAllByOrderBySubmittedAtDesc();
    List<Submission> findByAssignment_AcademicClass_IdOrderBySubmittedAtDesc(Long classId);
    List<Submission> findByAssignment_IdOrderBySubmittedAtDesc(Long assignmentId);
    long countByStudent_Id(Long studentId);
    boolean existsByStudent_IdAndAssignment_IdAndContent(Long studentId, Long assignmentId, String content);

    @Query("""
            select s.score from Submission s
            left join s.assignment a
            left join a.academicClass c
            where s.score is not null
              and (:classId is null or c.id = :classId)
            """)
    List<Integer> findGradedScores(@Param("classId") Long classId);

    @Query("""
            select s.student.id as studentId,
                   s.student.name as studentName,
                   count(s.id) as gradedSubmissions,
                   avg(s.score) as averageScore
            from Submission s
            left join s.assignment a
            left join a.academicClass c
            where s.score is not null
              and (:classId is null or c.id = :classId)
            group by s.student.id, s.student.name
            order by avg(s.score) desc, count(s.id) desc, s.student.name asc
            """)
    List<StudentPerformance> findStudentRankings(@Param("classId") Long classId);

    interface StudentPerformance {
        Long getStudentId();
        String getStudentName();
        Long getGradedSubmissions();
        Double getAverageScore();
    }

    @Query("""
            select count(s) as total,
                   coalesce(sum(case when s.status = :submitted then 1 else 0 end), 0) as submitted,
                   coalesce(sum(case when s.status = :grading then 1 else 0 end), 0) as grading,
                   coalesce(sum(case when s.status = :graded then 1 else 0 end), 0) as graded,
                   coalesce(sum(case when s.status = :failed then 1 else 0 end), 0) as failed,
                   coalesce(sum(case when s.dueAtSnapshot is not null and s.submittedAt > s.dueAtSnapshot then 1 else 0 end), 0) as late,
                   coalesce(avg(s.score), 0) as averageScore
            from Submission s
            left join s.assignment a
            left join a.academicClass c
            where (:classId is null or c.id = :classId)
            """)
    SubmissionMetrics getMetrics(
            @Param("classId") Long classId,
            @Param("submitted") SubmissionStatus submitted,
            @Param("grading") SubmissionStatus grading,
            @Param("graded") SubmissionStatus graded,
            @Param("failed") SubmissionStatus failed
    );

    interface SubmissionMetrics {
        Long getTotal();
        Long getSubmitted();
        Long getGrading();
        Long getGraded();
        Long getFailed();
        Long getLate();
        Double getAverageScore();
    }
}
