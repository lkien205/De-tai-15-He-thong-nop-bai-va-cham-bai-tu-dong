package com.example.gradingsystem;

import com.example.gradingsystem.config.DemoAcademicDataInitializer;
import com.example.gradingsystem.config.DemoUserAccountInitializer;
import com.example.gradingsystem.config.QuestionBankDataInitializer;
import com.example.gradingsystem.config.ScheduleDataInitializer;
import com.example.gradingsystem.repository.AcademicClassRepository;
import com.example.gradingsystem.repository.AuditEventRepository;
import com.example.gradingsystem.repository.CourseRepository;
import com.example.gradingsystem.repository.ExamTemplateRepository;
import com.example.gradingsystem.repository.QuestionBankRepository;
import com.example.gradingsystem.repository.ScheduleEventRepository;
import com.example.gradingsystem.repository.TeacherRepository;
import com.example.gradingsystem.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class DemoDataInitializerIntegrationTest {
    @Autowired
    private DemoAcademicDataInitializer academicData;

    @Autowired
    private ScheduleDataInitializer schedulesData;

    @Autowired
    private QuestionBankDataInitializer questionsData;

    @Autowired
    private DemoUserAccountInitializer userAccountsData;

    @Autowired
    private CourseRepository courses;

    @Autowired
    private AcademicClassRepository classes;

    @Autowired
    private TeacherRepository teachers;

    @Autowired
    private ScheduleEventRepository scheduleEvents;

    @Autowired
    private QuestionBankRepository questions;

    @Autowired
    private ExamTemplateRepository examTemplates;

    @Autowired
    private AuditEventRepository auditEvents;

    @Autowired
    private UserAccountRepository userAccounts;

    @Test
    @Transactional
    void seedsAtLeastFiveExamplesPerNewAcademicScheduleAndQuestionAreaIdempotently() {
        assertTrue(courses.count() >= 5);
        assertTrue(classes.count() >= 5);
        assertTrue(teachers.count() >= 5);
        assertTrue(scheduleEvents.count() >= 5);
        assertTrue(questions.count() >= 8);
        assertTrue(examTemplates.count() >= 5);
        assertTrue(userAccounts.findByUsernameIgnoreCase("admin").isPresent());
        assertEquals("Quản trị viên", userAccounts.findByUsernameIgnoreCase("admin").orElseThrow().getDisplayName());
        assertEquals("Giảng viên", userAccounts.findByUsernameIgnoreCase("giangvien").orElseThrow().getDisplayName());
        assertTrue(userAccounts.findByUsernameIgnoreCase("teacher.demo").isEmpty());
        for (int index = 1; index <= 8; index++) {
            assertTrue(userAccounts.findByUsernameIgnoreCase("hocsinh%02d".formatted(index)).isPresent());
            assertTrue(userAccounts.findByUsernameIgnoreCase("student%02d".formatted(index)).isEmpty());
        }

        long courseCount = courses.count();
        long classCount = classes.count();
        long teacherCount = teachers.count();
        long scheduleCount = scheduleEvents.count();
        long questionCount = questions.count();
        long examCount = examTemplates.count();
        long auditCount = auditEvents.count();

        academicData.run();
        schedulesData.run();
        questionsData.run();
        userAccountsData.run();

        assertEquals(courseCount, courses.count());
        assertEquals(classCount, classes.count());
        assertEquals(teacherCount, teachers.count());
        assertEquals(scheduleCount, scheduleEvents.count());
        assertEquals(questionCount, questions.count());
        assertEquals(examCount, examTemplates.count());
        assertEquals(auditCount, auditEvents.count());
    }
}
