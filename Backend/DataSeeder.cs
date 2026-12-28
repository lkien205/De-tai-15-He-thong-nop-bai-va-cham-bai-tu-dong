using System.Security.Cryptography;
using GradingSystem.Data;
using GradingSystem.Models;
using GradingSystem.Services;
using Microsoft.EntityFrameworkCore;

namespace GradingSystem;

public static class DataSeeder
{
    private static readonly string[] StudentNames =
    [
        "Sinh viên 01", "Sinh viên 02", "Nguyễn Minh Anh", "Trần Gia Bảo",
        "Lê Hoàng Yến", "Phạm Quốc Huy", "Vũ Khánh Linh", "Đỗ Nhật Nam"
    ];

    private static readonly (string Title, string Description)[] AssignmentSeeds =
    [
        ("Thuật toán sắp xếp", "Giải thích thuật toán sắp xếp nổi bọt, phân tích độ phức tạp và nêu ví dụ đầu vào/đầu ra."),
        ("Cơ sở dữ liệu", "Thiết kế các bảng cho hệ thống nộp bài, nêu khóa chính, khóa ngoại và quan hệ giữa các bảng."),
        ("Tìm kiếm nhị phân", "Mô tả các bước tìm kiếm nhị phân, điều kiện áp dụng và minh họa bằng một dãy số."),
        ("Lập trình hướng đối tượng", "Phân biệt đóng gói, kế thừa, đa hình và trừu tượng; đưa ví dụ áp dụng."),
        ("Phân tích độ phức tạp", "Phân tích độ phức tạp thời gian và bộ nhớ của một thuật toán, kèm ví dụ."),
        ("Thiết kế REST API", "Đề xuất các endpoint REST cho một ứng dụng quản lý lớp học và giải thích HTTP method/status."),
        ("Kiểm thử phần mềm", "Trình bày một số test case cho chức năng đăng nhập, gồm dữ liệu vào và kết quả mong đợi.")
    ];

    public static async Task InitializeAsync(
        GradingDbContext db, IConfiguration configuration, ILogger logger, CancellationToken cancellationToken)
    {
        await db.Database.EnsureCreatedAsync(cancellationToken);
        await SeedStudentsAndAssignments(db, cancellationToken);
        await SeedAcademicData(db, cancellationToken);
        await SeedSampleSubmissions(db, cancellationToken);
        await SeedSchedule(db, cancellationToken);
        await SeedQuestions(db, cancellationToken);
        await SeedAccounts(db, configuration, logger, cancellationToken);
    }

    private static async Task SeedStudentsAndAssignments(GradingDbContext db, CancellationToken ct)
    {
        foreach (var name in StudentNames)
        {
            if (!await db.Students.AnyAsync(x => x.Name == name, ct))
                db.Students.Add(new Student { Name = name });
        }
        await db.SaveChangesAsync(ct);

        foreach (var (title, description) in AssignmentSeeds)
        {
            if (!await db.Assignments.AnyAsync(x => x.Title == title, ct))
                db.Assignments.Add(new Assignment { Title = title, Description = description });
        }
        await db.SaveChangesAsync(ct);
    }

    private static async Task SeedAcademicData(GradingDbContext db, CancellationToken ct)
    {
        var courseSeeds = new[]
        {
            ("CT101", "Nhập môn Công nghệ thông tin", "CT101-01", "Giảng viên", "giangvien@grading.local"),
            ("CT102", "Lập trình Java", "CT102-01", "Giảng viên Java", "teacher102@grading.local"),
            ("CT103", "Cơ sở dữ liệu", "CT103-01", "Giảng viên CSDL", "teacher103@grading.local"),
            ("CT104", "Mạng máy tính", "CT104-01", "Giảng viên mạng", "teacher104@grading.local"),
            ("CT105", "Phân tích hệ thống", "CT105-01", "Giảng viên phân tích", "teacher105@grading.local")
        };
        var roster = await db.Students.OrderBy(x => x.Id).ToListAsync(ct);
        foreach (var seed in courseSeeds)
        {
            var course = await db.Courses.SingleOrDefaultAsync(x => x.Code.ToUpper() == seed.Item1, ct);
            if (course is null)
            {
                course = new Course { Code = seed.Item1, Name = seed.Item2, Description = "Môn học mẫu dùng để quản lý lớp." };
                db.Courses.Add(course);
                await db.SaveChangesAsync(ct);
                AuditWriter.Record(db, null, "DEMO_COURSE_CREATED", "Course", course.Id, new { code = course.Code }, true);
                await db.SaveChangesAsync(ct);
            }

            var academicClass = await db.Classes.SingleOrDefaultAsync(
                x => x.CourseId == course.Id && x.ClassCode.ToUpper() == seed.Item3, ct);
            if (academicClass is null)
            {
                academicClass = new AcademicClass
                {
                    CourseId = course.Id,
                    ClassCode = seed.Item3,
                    Name = $"Lớp {seed.Item3}",
                    Term = "Học kỳ 1",
                    AcademicYear = "2026-2027"
                };
                db.Classes.Add(academicClass);
                await db.SaveChangesAsync(ct);
                AuditWriter.Record(db, null, "DEMO_CLASS_CREATED", "AcademicClass", academicClass.Id,
                    new { classCode = academicClass.ClassCode }, true);
                await db.SaveChangesAsync(ct);
            }

            var teacherEmail = seed.Item5;
            var teacher = await db.Teachers.SingleOrDefaultAsync(x => x.Email.ToLower() == teacherEmail.ToLower(), ct);
            if (teacher is null)
            {
                teacher = new Teacher { FullName = seed.Item4, Email = teacherEmail };
                db.Teachers.Add(teacher);
                await db.SaveChangesAsync(ct);
                AuditWriter.Record(db, null, "DEMO_TEACHER_CREATED", "Teacher", teacher.Id, new { email = teacher.Email }, true);
                await db.SaveChangesAsync(ct);
            }
            if (!await db.TeachingAssignments.AnyAsync(x => x.ClassId == academicClass.Id && x.TeacherId == teacher.Id, ct))
            {
                var teaching = new TeachingAssignment
                {
                    ClassId = academicClass.Id, TeacherId = teacher.Id, AssignedAt = DateTimeOffset.UtcNow
                };
                db.TeachingAssignments.Add(teaching);
                await db.SaveChangesAsync(ct);
                AuditWriter.Record(db, null, "DEMO_TEACHER_ASSIGNED", "TeachingAssignment", teaching.Id,
                    new { classId = academicClass.Id, teacherId = teacher.Id }, true);
                await db.SaveChangesAsync(ct);
            }

            var count = seed.Item1 == "CT101" ? roster.Count : Math.Min(5, roster.Count);
            for (var index = 0; index < count; index++)
            {
                var student = roster[(index + (seed.Item1 == "CT101" ? 0 : Array.IndexOf(courseSeeds, seed))) % roster.Count];
                var enrollment = await db.Enrollments.SingleOrDefaultAsync(
                    x => x.ClassId == academicClass.Id && x.StudentId == student.Id, ct);
                if (enrollment is null)
                {
                    enrollment = new ClassEnrollment
                    {
                        ClassId = academicClass.Id, StudentId = student.Id,
                        EnrolledAt = DateTimeOffset.UtcNow, Active = true
                    };
                    db.Enrollments.Add(enrollment);
                    await db.SaveChangesAsync(ct);
                    AuditWriter.Record(db, null, "DEMO_STUDENT_ENROLLED", "ClassEnrollment", enrollment.Id,
                        new { classId = academicClass.Id, studentId = student.Id }, true);
                    await db.SaveChangesAsync(ct);
                }
                else if (!enrollment.Active)
                {
                    enrollment.Active = true;
                    enrollment.EnrolledAt = DateTimeOffset.UtcNow;
                    await db.SaveChangesAsync(ct);
                }
            }
        }

        var primaryCourse = await db.Courses.SingleAsync(x => x.Code == "CT101", ct);
        var primaryClass = await db.Classes.SingleAsync(x => x.CourseId == primaryCourse.Id && x.ClassCode == "CT101-01", ct);
        foreach (var assignment in await db.Assignments.ToListAsync(ct))
            assignment.ClassId ??= primaryClass.Id;
        await db.SaveChangesAsync(ct);
    }

    private static async Task SeedSampleSubmissions(GradingDbContext db, CancellationToken ct)
    {
        var assignmentIds = new[]
        {
            await db.Assignments.Where(x => x.Title == "Thuật toán sắp xếp").Select(x => x.Id).SingleAsync(ct),
            await db.Assignments.Where(x => x.Title == "Cơ sở dữ liệu").Select(x => x.Id).SingleAsync(ct)
        };
        var students = await db.Students.OrderBy(x => x.Id).ToListAsync(ct);
        for (var assignmentIndex = 0; assignmentIndex < assignmentIds.Length; assignmentIndex++)
        {
            var assignment = await db.Assignments.SingleAsync(x => x.Id == assignmentIds[assignmentIndex], ct);
            foreach (var (student, index) in students.Select((student, index) => (student, index)))
            {
                var content = assignmentIndex == 0
                    ? $"Bài mẫu của {student.Name}: thuật toán sắp xếp nổi bọt so sánh các phần tử kề nhau; độ phức tạp trung bình là O(n^2)."
                    : $"Bài mẫu của {student.Name}: bảng students, assignments và submissions liên kết bằng khóa chính và khóa ngoại.";
                if (await db.Submissions.AnyAsync(x => x.StudentId == student.Id && x.AssignmentId == assignment.Id && x.Content == content, ct))
                    continue;
                var submission = new Submission
                {
                    AssignmentId = assignment.Id,
                    StudentId = student.Id,
                    Content = content,
                    SubmittedAt = DateTimeOffset.UtcNow,
                    DueAtSnapshot = assignment.DueAt,
                    LatePenaltyPerDaySnapshot = assignment.LatePenaltyPerDay,
                    AllowLateSnapshot = assignment.AllowLate,
                    Status = SubmissionStatus.GRADED
                };
                submission.SetResult(
                    assignmentIndex == 0 ? Math.Min(95, 72 + index * 3) : Math.Min(98, 76 + index * 2),
                    0,
                    assignmentIndex == 0
                        ? "Bài làm có giải thích thuật toán và phân tích độ phức tạp."
                        : "Bài làm nêu được các bảng và quan hệ dữ liệu chính.");
                db.Submissions.Add(submission);
            }
        }
        await db.SaveChangesAsync(ct);
    }

    private static async Task SeedSchedule(GradingDbContext db, CancellationToken ct)
    {
        var primaryClass = await db.Classes
            .Include(x => x.Course)
            .SingleAsync(x => x.ClassCode == "CT101-01" && x.Course.Code == "CT101", ct);
        var deadline = DateTimeOffset.UtcNow.AddDays(7);
        foreach (var assignment in await db.Assignments.Where(x => x.ClassId == primaryClass.Id && x.DueAt == null).ToListAsync(ct))
        {
            assignment.DueAt = deadline;
            assignment.LatePenaltyPerDay = 2;
            assignment.AllowLate = true;
        }

        var samples = new[]
        {
            (primaryClass.Id, "Buoi hoc mau", ScheduleEventType.CLASS, 2, 120, "Phòng A101"),
            (primaryClass.Id, "Kiem tra mau", ScheduleEventType.EXAM, 9, 90, "Phòng B204"),
            (primaryClass.Id, "Thuc hanh SQL", ScheduleEventType.CLASS, 4, 120, "Phòng máy C202"),
            (primaryClass.Id, "Workshop thiet ke REST API", ScheduleEventType.OTHER, 6, 90, "Phòng A102"),
            (primaryClass.Id, "Thi giua ky CT101", ScheduleEventType.EXAM, 12, 120, "Phòng B204")
        };
        var classes = await db.Classes.Include(x => x.Course).ToListAsync(ct);
        foreach (var (courseCode, title, type, offset, duration, room) in new[]
        {
            ("CT102", "Thuc hanh Java", ScheduleEventType.CLASS, 3, 120, "Phòng lab J1"),
            ("CT103", "Thiet ke co so du lieu", ScheduleEventType.CLASS, 5, 120, "Phòng lab D1"),
            ("CT104", "Thuc hanh mang", ScheduleEventType.CLASS, 7, 120, "Phòng lab N1"),
            ("CT105", "Bao ve mo hinh he thong", ScheduleEventType.EXAM, 14, 90, "Phòng A203")
        })
        {
            var matching = classes.Single(x => x.Course.Code == courseCode);
            if (!await db.ScheduleEvents.AnyAsync(x => x.ClassId == matching.Id && x.Title == title, ct))
            {
                var startsAt = DateTimeOffset.UtcNow.AddDays(offset).AddHours(9);
                db.ScheduleEvents.Add(new ScheduleEvent
                {
                    ClassId = matching.Id, Title = title, Type = type, StartsAt = startsAt,
                    EndsAt = startsAt.AddMinutes(duration), Room = room, Description = "Lịch học mẫu."
                });
            }
        }
        foreach (var (classId, title, type, offset, duration, room) in samples)
        {
            if (await db.ScheduleEvents.AnyAsync(x => x.ClassId == classId && x.Title == title, ct)) continue;
            var startsAt = DateTimeOffset.UtcNow.AddDays(offset).AddHours(9);
            db.ScheduleEvents.Add(new ScheduleEvent
            {
                ClassId = classId, Title = title, Type = type, StartsAt = startsAt,
                EndsAt = startsAt.AddMinutes(duration), Room = room, Description = "Lịch học mẫu."
            });
        }
        await db.SaveChangesAsync(ct);
    }

    private static async Task SeedQuestions(GradingDbContext db, CancellationToken ct)
    {
        var questions = new[]
        {
            new QuestionSeed("Do phuc tap trung binh cua Bubble Sort la bao nhieu?", QuestionType.MULTIPLE_CHOICE,
                ["O(n)", "O(n log n)", "O(n^2)", "O(log n)"], "O(n^2)", 10),
            new QuestionSeed("Khoa chinh trong co so du lieu co muc dich gi?", QuestionType.SHORT_ANSWER,
                [], "Dinh danh duy nhat moi ban ghi trong bang.", 10),
            new QuestionSeed("Neu cac buoc chinh cua tim kiem nhi phan.", QuestionType.SHORT_ANSWER,
                [], "So sanh voi phan tu giua va tiep tuc tren nua mang phu hop.", 10),
            new QuestionSeed("HTTP status nao thuong dung khi tao tai nguyen thanh cong?", QuestionType.MULTIPLE_CHOICE,
                ["200 OK", "201 Created", "204 No Content", "404 Not Found"], "201 Created", 10),
            new QuestionSeed("Phan biet HTTP PUT va PATCH.", QuestionType.SHORT_ANSWER,
                [], "PUT thay the toan bo tai nguyen; PATCH cap nhat mot phan.", 15),
            new QuestionSeed("Trong Java, dong goi (encapsulation) chu yeu su dung cach nao?", QuestionType.MULTIPLE_CHOICE,
                ["An du lieu bang private va cung cap phuong thuc truy cap", "Viet tat ca thuoc tinh thanh public", "Chi su dung static", "Ke thua tu moi lop"],
                "An du lieu bang private va cung cap phuong thuc truy cap", 10),
            new QuestionSeed("Ke ten hai test case quan trong cho chuc nang dang nhap.", QuestionType.SHORT_ANSWER,
                [], "Dang nhap dung mat khau; tu choi mat khau sai hoac tai khoan khong ton tai.", 15),
            new QuestionSeed("Khoa ngoai giup dam bao dieu gi?", QuestionType.SHORT_ANSWER,
                [], "Tinh toan ven tham chieu giua ban ghi cua cac bang lien quan.", 10)
        };
        var ids = new Dictionary<string, long>();
        foreach (var seed in questions)
        {
            var question = await db.Questions.Include(x => x.Options).SingleOrDefaultAsync(x => x.Prompt == seed.Prompt, ct);
            if (question is null)
            {
                question = new QuestionBankItem
                {
                    Prompt = seed.Prompt, Type = seed.Type, ExpectedAnswer = seed.Answer, DefaultPoints = seed.Points,
                    Options = seed.Options.Select((value, order) => new QuestionOption { OptionOrder = order, OptionText = value }).ToList()
                };
                db.Questions.Add(question);
                await db.SaveChangesAsync(ct);
                AuditWriter.Record(db, null, "QUESTION_CREATED", "QuestionBankItem", question.Id,
                    new { type = question.Type.ToString(), defaultPoints = question.DefaultPoints }, true);
                await db.SaveChangesAsync(ct);
            }
            ids.Add(seed.Prompt, question.Id);
        }

        var templates = new[]
        {
            new TemplateSeed("Bo de thuat toan co ban", "Mang, sap xep va tim kiem.", [0, 2, 5]),
            new TemplateSeed("Bo de co so du lieu", "Khoa chinh, khoa ngoai va mo hinh du lieu.", [1, 7, 6]),
            new TemplateSeed("Bo de thiet ke REST API", "HTTP method, status code va kiem thu endpoint.", [3, 4, 6]),
            new TemplateSeed("Kiem tra giua ky tong hop", "Cau hoi tong hop thuat toan, co so du lieu va API.", [0, 1, 3, 4]),
            new TemplateSeed("Bo de Java va kiem thu", "Lap trinh huong doi tuong va kiem thu phan mem.", [5, 6, 2])
        };
        foreach (var seed in templates)
        {
            var template = await db.ExamTemplates.Include(x => x.Questions)
                .SingleOrDefaultAsync(x => x.Title.ToLower() == seed.Title.ToLower(), ct);
            if (template is null)
            {
                template = new ExamTemplate { Title = seed.Title, Description = seed.Description, CreatedAt = DateTimeOffset.UtcNow };
                db.ExamTemplates.Add(template);
                await db.SaveChangesAsync(ct);
                AuditWriter.Record(db, null, "EXAM_TEMPLATE_CREATED", "ExamTemplate", template.Id, new { title = template.Title }, true);
                await db.SaveChangesAsync(ct);
            }
            var position = await db.ExamTemplateQuestions.Where(x => x.ExamTemplateId == template.Id)
                .Select(x => (int?)x.Position).MaxAsync(ct) ?? 0;
            foreach (var questionIndex in seed.QuestionIndexes)
            {
                var questionId = ids[questions[questionIndex].Prompt];
                if (await db.ExamTemplateQuestions.AnyAsync(
                        x => x.ExamTemplateId == template.Id && x.QuestionId == questionId, ct)) continue;
                db.ExamTemplateQuestions.Add(new ExamTemplateQuestion
                {
                    ExamTemplateId = template.Id,
                    QuestionId = questionId,
                    Position = ++position,
                    Points = questions[questionIndex].Points
                });
            }
            await db.SaveChangesAsync(ct);
        }
    }

    private static async Task SeedAccounts(
        GradingDbContext db, IConfiguration configuration, ILogger logger, CancellationToken ct)
    {
        var students = await db.Students.ToDictionaryAsync(x => x.Name, ct);
        var seeds = new List<(string Username, string Display, UserRole Role, long? StudentId)>
        {
            ("admin", "Quản trị viên", UserRole.ADMIN, null),
            ("giangvien", "Giảng viên", UserRole.TEACHER, null)
        };
        for (var i = 0; i < StudentNames.Length; i++)
            seeds.Add(($"hocsinh{i + 1:00}", StudentNames[i], UserRole.STUDENT, students[StudentNames[i]].Id));

        var legacyAccounts = await db.UserAccounts
            .Where(x => x.Username == "teacher.demo"
                        || x.Username.StartsWith("student0"))
            .ToListAsync(ct);
        foreach (var account in legacyAccounts)
        {
            var oldUsername = account.Username;
            var index = -1;
            for (var studentIndex = 0; studentIndex < StudentNames.Length; studentIndex++)
            {
                if (!oldUsername.Equals($"student{studentIndex + 1:00}", StringComparison.OrdinalIgnoreCase)) continue;
                index = studentIndex;
                break;
            }
            var newUsername = oldUsername.Equals("teacher.demo", StringComparison.OrdinalIgnoreCase)
                ? "giangvien"
                : index >= 0 ? $"hocsinh{index + 1:00}" : oldUsername;
            var displayName = index >= 0 ? StudentNames[index] : "Giảng viên";
            if (await db.UserAccounts.AnyAsync(
                    x => x.Username.ToLower() == newUsername.ToLower() && x.Id != account.Id, ct))
                throw new InvalidOperationException($"Both legacy and current accounts exist for {newUsername}.");
            account.Username = newUsername;
            account.DisplayName = displayName;
            AuditWriter.Record(db, null, "USER_ACCOUNT_RENAMED", "UserAccount", account.Id,
                new { from = oldUsername, to = newUsername }, true);
        }
        await db.SaveChangesAsync(ct);

        var missing = new List<(string Username, string Display, UserRole Role, long? StudentId)>();
        foreach (var seed in seeds)
            if (!await db.UserAccounts.AnyAsync(x => x.Username.ToLower() == seed.Username.ToLower(), ct))
                missing.Add(seed);

        var configuredPassword = configuration["DEMO_PASSWORD"] ?? configuration["DemoPassword"];
        var password = configuredPassword;
        if (missing.Count > 0 && string.IsNullOrWhiteSpace(password))
        {
            password = Convert.ToBase64String(RandomNumberGenerator.GetBytes(24)).TrimEnd('=').Replace('+', '-').Replace('/', '_');
            logger.LogWarning("Generated one-time password for new sample accounts: {Password}", password);
        }
        foreach (var seed in seeds)
        {
            var account = await db.UserAccounts.SingleOrDefaultAsync(
                x => x.Username.ToLower() == seed.Username.ToLower(), ct);
            if (account is null)
            {
                account = new UserAccount
                {
                    Username = seed.Username,
                    DisplayName = seed.Display,
                    PasswordHash = BCrypt.Net.BCrypt.HashPassword(password),
                    Role = seed.Role,
                    StudentId = seed.StudentId,
                    Enabled = true
                };
                db.UserAccounts.Add(account);
                await db.SaveChangesAsync(ct);
                AuditWriter.Record(db, null, "USER_ACCOUNT_CREATED", "UserAccount", account.Id,
                    new { username = account.Username, role = account.Role.ToString() }, true);
                await db.SaveChangesAsync(ct);
            }
            else
            {
                account.Username = seed.Username;
                account.DisplayName = seed.Display;
                if (!string.IsNullOrWhiteSpace(configuredPassword)
                    && !BCrypt.Net.BCrypt.Verify(configuredPassword, account.PasswordHash))
                {
                    account.PasswordHash = BCrypt.Net.BCrypt.HashPassword(configuredPassword);
                    AuditWriter.Record(db, null, "DEMO_ACCOUNT_PASSWORD_CONFIGURED", "UserAccount", account.Id,
                        new { username = account.Username }, true);
                }
            }
        }
        await db.SaveChangesAsync(ct);
    }

    private sealed record QuestionSeed(string Prompt, QuestionType Type, string[] Options, string Answer, int Points);
    private sealed record TemplateSeed(string Title, string Description, int[] QuestionIndexes);
}
