package com.example.gradingsystem.config;

import com.example.gradingsystem.model.Assignment;
import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Submission;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.SubmissionRepository;
import com.example.gradingsystem.repository.StudentRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;

import java.util.List;

@Configuration
@Profile("api")
public class DataInitializer {
    @Bean
    @Order(1)
    CommandLineRunner seedData(AssignmentRepository assignments,
                               StudentRepository students,
                               SubmissionRepository submissions) {
        return args -> {
            List<Assignment> sampleAssignments = List.of(
                    new Assignment(
                            "Thuật toán sắp xếp",
                            "Giải thích thuật toán sắp xếp nổi bọt, phân tích độ phức tạp và nêu ví dụ đầu vào/đầu ra."),
                    new Assignment(
                            "Cơ sở dữ liệu",
                            "Thiết kế các bảng cho hệ thống nộp bài, nêu khóa chính, khóa ngoại và quan hệ giữa các bảng."),
                    new Assignment(
                            "Tìm kiếm nhị phân",
                            "Mô tả các bước tìm kiếm nhị phân, điều kiện áp dụng và minh họa bằng một dãy số."),
                    new Assignment(
                            "Lập trình hướng đối tượng",
                            "Phân biệt đóng gói, kế thừa, đa hình và trừu tượng; đưa ví dụ áp dụng."),
                    new Assignment(
                            "Phân tích độ phức tạp",
                            "Phân tích độ phức tạp thời gian và bộ nhớ của một thuật toán, kèm ví dụ."),
                    new Assignment(
                            "Thiết kế REST API",
                            "Đề xuất các endpoint REST cho một ứng dụng quản lý lớp học và giải thích HTTP method/status."),
                    new Assignment(
                            "Kiểm thử phần mềm",
                            "Trình bày một số test case cho chức năng đăng nhập, gồm dữ liệu vào và kết quả mong đợi.")
            );
            for (Assignment assignment : sampleAssignments) {
                if (!assignments.existsByTitle(assignment.getTitle())) {
                    assignments.save(assignment);
                }
            }

            List<String> sampleStudents = List.of(
                    "Sinh viên 01",
                    "Sinh viên 02",
                    "Nguyễn Minh Anh",
                    "Trần Gia Bảo",
                    "Lê Hoàng Yến",
                    "Phạm Quốc Huy",
                    "Vũ Khánh Linh",
                    "Đỗ Nhật Nam"
            );
            for (String name : sampleStudents) {
                if (!students.existsByName(name)) {
                    students.save(new Student(name));
                }
            }

            Assignment sortingAssignment = assignments.findByTitle("Thuật toán sắp xếp")
                    .orElseThrow(() -> new IllegalStateException("Seed assignment is missing: Thuật toán sắp xếp"));
            Assignment databaseAssignment = assignments.findByTitle("Cơ sở dữ liệu")
                    .orElseThrow(() -> new IllegalStateException("Seed assignment is missing: Cơ sở dữ liệu"));
            List<Student> allStudents = students.findAll();
            for (int index = 0; index < allStudents.size(); index++) {
                Student student = allStudents.get(index);
                seedSampleSubmission(
                        submissions,
                        student,
                        sortingAssignment,
                        "Bài mẫu của " + student.getName()
                                + ": thuật toán sắp xếp nổi bọt so sánh các phần tử kề nhau; độ phức tạp trung bình là O(n^2).",
                        Math.min(95, 72 + index * 3),
                        "Bài làm có giải thích thuật toán và phân tích độ phức tạp."
                );
                seedSampleSubmission(
                        submissions,
                        student,
                        databaseAssignment,
                        "Bài mẫu của " + student.getName()
                                + ": bảng students, assignments và submissions liên kết bằng khóa chính và khóa ngoại.",
                        Math.min(98, 76 + index * 2),
                        "Bài làm nêu được các bảng và quan hệ dữ liệu chính."
                );
            }
        };
    }

    private void seedSampleSubmission(SubmissionRepository submissions,
                                      Student student,
                                      Assignment assignment,
                                      String content,
                                      int score,
                                      String feedback) {
        if (submissions.existsByStudent_IdAndAssignment_IdAndContent(
                student.getId(), assignment.getId(), content)) {
            return;
        }

        Submission submission = new Submission(assignment, student, content);
        submission.setResult(score, feedback);
        submissions.save(submission);
    }
}
