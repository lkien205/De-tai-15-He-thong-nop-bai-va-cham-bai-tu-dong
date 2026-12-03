package com.example.gradingsystem;

import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import com.example.gradingsystem.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class ReportPersistenceIntegrationTest {
    @Autowired
    private AssignmentRepository assignments;

    @Autowired
    private StudentRepository students;

    @Autowired
    private SubmissionRepository submissions;

    @Autowired
    private ReportService reports;

    @Test
    @Transactional
    void dashboardAndCsvIncludePersistedSubmissions() {
        long previousTotal = reports.dashboard(null).totalSubmissions();
        Assignment assignment = assignments.saveAndFlush(new Assignment(
                "Report integration " + System.nanoTime(),
                "Report integration data"
        ));
        Student student = students.saveAndFlush(new Student("Report integration student"));
        Submission submission = submissions.saveAndFlush(
                new Submission(assignment, student, "Integration answer")
        );
        submission.setResult(75, 0, "Integration feedback");
        submissions.saveAndFlush(submission);

        var dashboard = reports.dashboard(null);
        String csv = reports.submissionsCsv(null);

        assertEquals(previousTotal + 1, dashboard.totalSubmissions());
        assertTrue(csv.contains("\"Integration feedback\""));
    }
}
