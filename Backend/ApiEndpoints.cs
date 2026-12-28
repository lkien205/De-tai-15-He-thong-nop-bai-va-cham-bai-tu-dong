using System.Globalization;
using System.Security.Claims;
using System.Text;
using System.Text.RegularExpressions;
using GradingSystem.Data;
using GradingSystem.Messaging;
using GradingSystem.Models;
using GradingSystem.Services;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authentication.Cookies;
using Microsoft.EntityFrameworkCore;

namespace GradingSystem;

public static class ApiEndpoints
{
    private const string TeacherPolicy = "TeacherOrAdmin";

    public static void MapAuthentication(WebApplication app)
    {
        app.MapPost("/auth/login", async (
            LoginRequest request, HttpContext context, GradingDbContext db, CancellationToken ct) =>
        {
            var username = request.Username.Trim();
            var account = await db.UserAccounts.SingleOrDefaultAsync(
                x => x.Username.ToLower() == username.ToLower(), ct);
            if (account is null || !account.Enabled || !BCrypt.Net.BCrypt.Verify(request.Password, account.PasswordHash))
                return Results.Json(new { error = "Invalid username or password." }, statusCode: 401);

            var claims = new List<Claim>
            {
                new(ClaimTypes.NameIdentifier, account.Id.ToString(CultureInfo.InvariantCulture)),
                new(ClaimTypes.Name, account.Username),
                new(ClaimTypes.Role, account.Role.ToString())
            };
            if (account.StudentId.HasValue)
                claims.Add(new Claim("studentId", account.StudentId.Value.ToString(CultureInfo.InvariantCulture)));
            await context.SignInAsync(CookieAuthenticationDefaults.AuthenticationScheme,
                new ClaimsPrincipal(new ClaimsIdentity(claims, CookieAuthenticationDefaults.AuthenticationScheme)));
            return Results.Ok(ToSessionResponse(account));
        }).AddEndpointFilter<ValidationFilter>();

        app.MapGet("/auth/me", async (ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var accountId = AccountId(principal);
            var account = await db.UserAccounts.FindAsync([accountId], ct);
            return account is null
                ? Results.Unauthorized()
                : Results.Ok(ToSessionResponse(account));
        }).RequireAuthorization();

        app.MapPost("/auth/change-password", async (
            ChangePasswordRequest request, ClaimsPrincipal principal,
            GradingDbContext db, CancellationToken ct) =>
        {
            if (!string.Equals(request.NewPassword, request.ConfirmPassword, StringComparison.Ordinal))
                return Results.BadRequest(new { error = "Mật khẩu mới xác nhận không khớp." });
            if (Encoding.UTF8.GetByteCount(request.NewPassword) > 72)
                return Results.BadRequest(new { error = "Mật khẩu mới không được vượt quá 72 byte." });
            var account = await db.UserAccounts.FindAsync([AccountId(principal)], ct);
            if (account is null) return Results.Unauthorized();
            if (!BCrypt.Net.BCrypt.Verify(request.CurrentPassword, account.PasswordHash))
                return Results.BadRequest(new { error = "Mật khẩu hiện tại không đúng." });
            account.PasswordHash = BCrypt.Net.BCrypt.HashPassword(request.NewPassword);
            AuditWriter.Record(db, principal, "PASSWORD_CHANGED", "UserAccount", account.Id,
                new { username = account.Username });
            await db.SaveChangesAsync(ct);
            return Results.NoContent();
        }).RequireAuthorization().AddEndpointFilter<ValidationFilter>();

        app.MapPost("/auth/logout", async (HttpContext context) =>
        {
            await context.SignOutAsync(CookieAuthenticationDefaults.AuthenticationScheme);
            return Results.NoContent();
        }).RequireAuthorization();
    }

    public static void MapApiEndpoints(WebApplication app)
    {
        var api = app.MapGroup("").RequireAuthorization().AddEndpointFilter<ValidationFilter>();
        var staff = api.MapGroup("").RequireAuthorization(TeacherPolicy);

        api.MapGet("/assignments", async (
            string? search, long? classId, GradingDbContext db, CancellationToken ct) =>
        {
            var query = db.Assignments.AsNoTracking().AsQueryable();
            if (!string.IsNullOrWhiteSpace(search))
            {
                var term = search.Trim().ToLower();
                query = query.Where(x => x.Title.ToLower().Contains(term) || x.Description.ToLower().Contains(term));
            }
            if (classId.HasValue) query = query.Where(x => x.ClassId == classId.Value);
            var assignments = await query.OrderBy(x => x.Title).ToListAsync(ct);
            return Results.Ok(assignments.Select(ResponseMappers.Assignment));
        });

        api.MapGet("/assignments/upcoming", async (
            int? days, GradingDbContext db, CancellationToken ct) =>
        {
            var range = days ?? 7;
            if (range is < 1 or > 30) return Results.BadRequest(new { error = "days must be between 1 and 30." });
            var now = DateTimeOffset.UtcNow;
            var assignments = await db.Assignments.AsNoTracking()
                .Where(x => x.DueAt >= now && x.DueAt <= now.AddDays(range))
                .OrderBy(x => x.DueAt)
                .ToListAsync(ct);
            return Results.Ok(assignments.Select(ResponseMappers.Assignment));
        });

        api.MapGet("/students", async (ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var query = db.Students.AsNoTracking().AsQueryable();
            if (principal.IsInRole(nameof(UserRole.STUDENT)))
            {
                var studentId = StudentId(principal);
                if (studentId is null) return Results.Forbid();
                query = query.Where(x => x.Id == studentId.Value);
            }
            var students = await query.OrderBy(x => x.Id)
                .Select(x => new StudentResponse(x.Id, x.Name, x.Submissions.LongCount()))
                .ToListAsync(ct);
            return Results.Ok(students);
        });

        api.MapPost("/assignments/{id:long}/submissions", async (
            long id, CreateSubmissionRequest request, ClaimsPrincipal principal,
            GradingDbContext db, RabbitBus bus, CancellationToken ct) =>
        {
            if (!CanAccessStudent(principal, request.StudentId)) return Results.Forbid();
            var assignment = await db.Assignments.FindAsync([id], ct);
            if (assignment is null) return NotFound("Assignment not found: " + id);
            if (!await db.Students.AnyAsync(x => x.Id == request.StudentId, ct))
                return NotFound("Student not found: " + request.StudentId);
            if (assignment.DueAt is { } dueAt && !assignment.AllowLate && DateTimeOffset.UtcNow > dueAt)
                return Conflict("The assignment no longer accepts late submissions.");
            var content = request.Content.Trim();
            if (await db.Submissions.AnyAsync(
                    x => x.StudentId == request.StudentId && x.AssignmentId == id && x.Content == content, ct))
                return Conflict("An identical submission already exists for this assignment.");
            var submission = new Submission
            {
                AssignmentId = id,
                StudentId = request.StudentId,
                Content = content,
                SubmittedAt = DateTimeOffset.UtcNow,
                DueAtSnapshot = assignment.DueAt,
                LatePenaltyPerDaySnapshot = assignment.LatePenaltyPerDay,
                AllowLateSnapshot = assignment.AllowLate,
                Status = SubmissionStatus.SUBMITTED
            };
            db.Submissions.Add(submission);
            await using var transaction = await db.Database.BeginTransactionAsync(ct);
            await db.SaveChangesAsync(ct);
            AuditWriter.Record(db, principal, "SUBMISSION_CREATED", "Submission", submission.Id,
                new { assignmentId = id, studentId = request.StudentId });
            await db.SaveChangesAsync(ct);
            await transaction.CommitAsync(ct);
            await bus.PublishAsync(GradingWorkerService.GradingQueue, new GradingRequest(submission.Id), ct);
            return Results.Accepted($"/submissions/{submission.Id}", ResponseMappers.Submission(submission));
        });

        api.MapGet("/submissions/{id:long}", async (
            long id, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var submission = await db.Submissions.AsNoTracking().SingleOrDefaultAsync(x => x.Id == id, ct);
            if (submission is null) return NotFound("Submission not found: " + id);
            if (!CanAccessStudent(principal, submission.StudentId)) return Results.Forbid();
            return Results.Ok(ResponseMappers.Submission(submission));
        });

        api.MapGet("/students/{studentId:long}/submissions", async (
            long studentId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            if (!CanAccessStudent(principal, studentId)) return Results.Forbid();
            if (!await db.Students.AnyAsync(x => x.Id == studentId, ct))
                return NotFound("Student not found: " + studentId);
            var results = await db.Submissions.AsNoTracking().Where(x => x.StudentId == studentId)
                .OrderByDescending(x => x.SubmittedAt).ToListAsync(ct);
            return Results.Ok(results.Select(ResponseMappers.Submission));
        });

        api.MapGet("/students/{studentId:long}/submissions/page", async (
            long studentId, int? page, int? size, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            if (!CanAccessStudent(principal, studentId)) return Results.Forbid();
            var pageNumber = page ?? 0;
            var pageSize = size ?? 20;
            if (pageNumber < 0 || pageSize is < 1 or > 100)
                return Results.BadRequest(new { error = "page must be non-negative and size must be between 1 and 100." });
            if (!await db.Students.AnyAsync(x => x.Id == studentId, ct))
                return NotFound("Student not found: " + studentId);
            var query = db.Submissions.AsNoTracking().Where(x => x.StudentId == studentId);
            var total = await query.LongCountAsync(ct);
            var submissions = await query.OrderByDescending(x => x.SubmittedAt)
                .Skip(pageNumber * pageSize).Take(pageSize).ToListAsync(ct);
            return Results.Ok(new SubmissionPageResponse(
                submissions.Select(ResponseMappers.Submission).ToArray(),
                pageNumber, pageSize, total, (int)Math.Ceiling(total / (double)pageSize)));
        });

        staff.MapPut("/submissions/{id:long}/grade", async (
            long id, ManualGradeRequest request, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var submission = await db.Submissions.SingleOrDefaultAsync(x => x.Id == id, ct);
            if (submission is null) return NotFound("Submission not found.");
            if (submission.Status == SubmissionStatus.GRADING)
                return Conflict("Submission cannot be manually graded while automatic grading is in progress.");
            submission.SetResult(request.Score, 0, request.Feedback.Trim());
            AuditWriter.Record(db, principal, "SUBMISSION_MANUALLY_GRADED", "Submission", id,
                new { score = request.Score, studentId = submission.StudentId, assignmentId = submission.AssignmentId });
            await db.SaveChangesAsync(ct);
            return Results.Ok(ResponseMappers.Submission(submission));
        });

        MapAcademicEndpoints(api, staff);
        MapScheduleEndpoints(api, staff);
        MapAuditEndpoints(staff);
        MapReportEndpoints(staff);
        MapQuestionEndpoints(staff);
    }

    private static void MapAcademicEndpoints(RouteGroupBuilder api, RouteGroupBuilder staff)
    {
        staff.MapGet("/courses", async (GradingDbContext db, CancellationToken ct) =>
        {
            var courses = await db.Courses.AsNoTracking().OrderBy(x => x.Code).ToListAsync(ct);
            return Results.Ok(courses.Select(ResponseMappers.Course));
        });

        staff.MapPost("/courses", async (
            CourseRequest request, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var code = request.Code.Trim().ToUpperInvariant();
            if (await db.Courses.AnyAsync(x => x.Code.ToUpper() == code, ct))
                return Conflict("Course code already exists: " + code);
            var course = new Course
            {
                Code = code, Name = request.Name.Trim(), Description = Clean(request.Description)
            };
            db.Courses.Add(course);
            await AuditWriter.SaveNewWithAuditAsync(db, principal, "COURSE_CREATED", "Course", course,
                x => x.Id, new { code = course.Code, name = course.Name }, ct);
            return Results.Created($"/courses/{course.Id}", ResponseMappers.Course(course));
        });

        staff.MapGet("/classes", async (long? courseId, GradingDbContext db, CancellationToken ct) =>
        {
            var query = db.Classes.AsNoTracking().Include(x => x.Course).AsQueryable();
            if (courseId.HasValue) query = query.Where(x => x.CourseId == courseId.Value);
            var classes = await query.OrderBy(x => x.ClassCode).ToListAsync(ct);
            return Results.Ok(classes.Select(ResponseMappers.Class));
        });

        staff.MapPost("/classes", async (
            ClassRequest request, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var course = await db.Courses.FindAsync([request.CourseId], ct);
            if (course is null) return NotFound("Course not found: " + request.CourseId);
            var classCode = request.ClassCode.Trim().ToUpperInvariant();
            if (await db.Classes.AnyAsync(x => x.CourseId == course.Id && x.ClassCode.ToUpper() == classCode, ct))
                return Conflict("Class code already exists for this course: " + classCode);
            var academicClass = new AcademicClass
            {
                CourseId = course.Id, Course = course, ClassCode = classCode, Name = request.Name.Trim(),
                Term = request.Term.Trim(), AcademicYear = request.AcademicYear.Trim()
            };
            db.Classes.Add(academicClass);
            await AuditWriter.SaveNewWithAuditAsync(db, principal, "CLASS_CREATED", "AcademicClass", academicClass,
                x => x.Id, new { courseId = course.Id, classCode, term = academicClass.Term, academicYear = academicClass.AcademicYear }, ct);
            return Results.Created($"/classes/{academicClass.Id}", ResponseMappers.Class(academicClass));
        });

        staff.MapGet("/teachers", async (GradingDbContext db, CancellationToken ct) =>
            Results.Ok(await db.Teachers.AsNoTracking().OrderBy(x => x.FullName)
                .Select(x => new TeacherResponse(x.Id, x.FullName, x.Email)).ToListAsync(ct)));

        staff.MapPost("/teachers", async (
            TeacherRequest request, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var email = request.Email.Trim().ToLowerInvariant();
            if (await db.Teachers.AnyAsync(x => x.Email.ToLower() == email, ct))
                return Conflict("Teacher email already exists: " + email);
            var teacher = new Teacher { FullName = request.FullName.Trim(), Email = email };
            db.Teachers.Add(teacher);
            await AuditWriter.SaveNewWithAuditAsync(db, principal, "TEACHER_CREATED", "Teacher", teacher,
                x => x.Id, new { email }, ct);
            return Results.Created($"/teachers/{teacher.Id}", new TeacherResponse(teacher.Id, teacher.FullName, teacher.Email));
        });

        staff.MapGet("/classes/{classId:long}/students", async (
            long classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Classes.AnyAsync(x => x.Id == classId, ct)) return NotFound($"Class not found: {classId}");
            var roster = await db.Enrollments.AsNoTracking().Where(x => x.ClassId == classId && x.Active)
                .OrderBy(x => x.Student.Name)
                .Select(x => new RosterStudentResponse(x.StudentId, x.Student.Name, x.EnrolledAt)).ToListAsync(ct);
            return Results.Ok(roster);
        });

        staff.MapPost("/classes/{classId:long}/students/{studentId:long}", async (
            long classId, long studentId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Classes.AnyAsync(x => x.Id == classId, ct)) return NotFound($"Class not found: {classId}");
            var student = await db.Students.FindAsync([studentId], ct);
            if (student is null) return NotFound($"Student not found: {studentId}");
            var enrollment = await db.Enrollments.SingleOrDefaultAsync(
                x => x.ClassId == classId && x.StudentId == studentId, ct);
            if (enrollment is { Active: true }) return Conflict("Student is already enrolled in this class.");
            if (enrollment is null)
            {
                enrollment = new ClassEnrollment
                {
                    ClassId = classId, StudentId = studentId, EnrolledAt = DateTimeOffset.UtcNow, Active = true
                };
                db.Enrollments.Add(enrollment);
                await AuditWriter.SaveNewWithAuditAsync(db, principal, "STUDENT_ENROLLED", "ClassEnrollment", enrollment,
                    x => x.Id, new { classId, studentId }, ct);
            }
            else
            {
                enrollment.Active = true;
                enrollment.EnrolledAt = DateTimeOffset.UtcNow;
                AuditWriter.Record(db, principal, "STUDENT_ENROLLED", "ClassEnrollment", enrollment.Id,
                    new { classId, studentId });
                await db.SaveChangesAsync(ct);
            }
            return Results.Created($"/classes/{classId}/students/{studentId}",
                new RosterStudentResponse(studentId, student.Name, enrollment.EnrolledAt));
        });

        staff.MapDelete("/classes/{classId:long}/students/{studentId:long}", async (
            long classId, long studentId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var enrollment = await db.Enrollments.SingleOrDefaultAsync(
                x => x.ClassId == classId && x.StudentId == studentId, ct);
            if (enrollment is null) return NotFound("Enrollment not found.");
            if (!enrollment.Active) return Conflict("Student is not currently enrolled in this class.");
            enrollment.Active = false;
            AuditWriter.Record(db, principal, "STUDENT_REMOVED_FROM_CLASS", "ClassEnrollment", enrollment.Id,
                new { classId, studentId });
            await db.SaveChangesAsync(ct);
            return Results.NoContent();
        });

        staff.MapGet("/classes/{classId:long}/teachers", async (
            long classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Classes.AnyAsync(x => x.Id == classId, ct)) return NotFound($"Class not found: {classId}");
            var teachers = await db.TeachingAssignments.AsNoTracking().Where(x => x.ClassId == classId)
                .OrderBy(x => x.Teacher.FullName)
                .Select(x => new TeachingAssignmentResponse(x.TeacherId, x.Teacher.FullName, x.Teacher.Email, x.AssignedAt))
                .ToListAsync(ct);
            return Results.Ok(teachers);
        });

        staff.MapPost("/classes/{classId:long}/teachers/{teacherId:long}", async (
            long classId, long teacherId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Classes.AnyAsync(x => x.Id == classId, ct)) return NotFound($"Class not found: {classId}");
            var teacher = await db.Teachers.FindAsync([teacherId], ct);
            if (teacher is null) return NotFound($"Teacher not found: {teacherId}");
            if (await db.TeachingAssignments.AnyAsync(x => x.ClassId == classId && x.TeacherId == teacherId, ct))
                return Conflict("Teacher is already assigned to this class.");
            var assignment = new TeachingAssignment
            {
                ClassId = classId, TeacherId = teacherId, AssignedAt = DateTimeOffset.UtcNow
            };
            db.TeachingAssignments.Add(assignment);
            await AuditWriter.SaveNewWithAuditAsync(db, principal, "TEACHER_ASSIGNED_TO_CLASS", "TeachingAssignment",
                assignment, x => x.Id, new { classId, teacherId }, ct);
            return Results.Created($"/classes/{classId}/teachers/{teacherId}",
                new TeachingAssignmentResponse(teacherId, teacher.FullName, teacher.Email, assignment.AssignedAt));
        });

        staff.MapDelete("/classes/{classId:long}/teachers/{teacherId:long}", async (
            long classId, long teacherId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var assignment = await db.TeachingAssignments.SingleOrDefaultAsync(
                x => x.ClassId == classId && x.TeacherId == teacherId, ct);
            if (assignment is null) return NotFound("Teacher assignment not found.");
            db.TeachingAssignments.Remove(assignment);
            AuditWriter.Record(db, principal, "TEACHER_REMOVED_FROM_CLASS", "TeachingAssignment", assignment.Id,
                new { classId, teacherId });
            await db.SaveChangesAsync(ct);
            return Results.NoContent();
        });

        staff.MapGet("/teachers/{teacherId:long}/classes", async (
            long teacherId, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Teachers.AnyAsync(x => x.Id == teacherId, ct)) return NotFound($"Teacher not found: {teacherId}");
            var assignments = await db.TeachingAssignments.AsNoTracking()
                .Include(x => x.AcademicClass).ThenInclude(x => x.Course)
                .Where(x => x.TeacherId == teacherId).OrderBy(x => x.AcademicClass.ClassCode).ToListAsync(ct);
            return Results.Ok(assignments.Select(x => ResponseMappers.Class(x.AcademicClass)));
        });

        staff.MapGet("/classes/{classId:long}/assignments", async (
            long classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Classes.AnyAsync(x => x.Id == classId, ct)) return NotFound($"Class not found: {classId}");
            return Results.Ok(await db.Assignments.AsNoTracking().Where(x => x.ClassId == classId)
                .OrderBy(x => x.Title).Select(x => new ClassAssignmentResponse(x.Id, x.Title, x.Description)).ToListAsync(ct));
        });

        staff.MapPost("/classes/{classId:long}/assignments", async (
            long classId, AssignmentLinkRequest request, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Classes.AnyAsync(x => x.Id == classId, ct)) return NotFound($"Class not found: {classId}");
            var assignment = await db.Assignments.SingleOrDefaultAsync(x => x.Id == request.AssignmentId, ct);
            if (assignment is null) return NotFound($"Assignment not found: {request.AssignmentId}");
            if (assignment.ClassId.HasValue && assignment.ClassId != classId)
                return Conflict("Assignment already belongs to another class.");
            assignment.ClassId = classId;
            AuditWriter.Record(db, principal, "ASSIGNMENT_LINKED_TO_CLASS", "Assignment", assignment.Id,
                new { classId, title = assignment.Title });
            await db.SaveChangesAsync(ct);
            return Results.Created($"/classes/{classId}/assignments/{assignment.Id}",
                new ClassAssignmentResponse(assignment.Id, assignment.Title, assignment.Description));
        });
    }

    private static void MapScheduleEndpoints(RouteGroupBuilder api, RouteGroupBuilder staff)
    {
        staff.MapGet("/classes/{classId:long}/schedule", async (
            long classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Classes.AnyAsync(x => x.Id == classId, ct)) return NotFound($"Class not found: {classId}");
            var events = await db.ScheduleEvents.AsNoTracking().Include(x => x.AcademicClass)
                .ThenInclude(x => x.Course).Where(x => x.ClassId == classId)
                .OrderBy(x => x.StartsAt).ToListAsync(ct);
            return Results.Ok(events.Select(ResponseMappers.Schedule));
        });

        staff.MapPost("/classes/{classId:long}/schedule", async (
            long classId, ScheduleEventRequest request, ClaimsPrincipal principal,
            GradingDbContext db, CancellationToken ct) =>
        {
            var validation = ValidateInterval(request);
            if (validation is not null) return Results.BadRequest(new { error = validation });
            var academicClass = await db.Classes.FindAsync([classId], ct);
            if (academicClass is null) return NotFound($"Class not found: {classId}");
            if (await HasScheduleOverlap(db, classId, null, request, ct))
                return Conflict("Schedule event overlaps an existing event.");
            var scheduleEvent = new ScheduleEvent
            {
                ClassId = classId,
                Title = request.Title.Trim(),
                Type = request.Type!.Value,
                StartsAt = request.StartsAt!.Value,
                EndsAt = request.EndsAt!.Value,
                Room = Clean(request.Room),
                Description = Clean(request.Description)
            };
            db.ScheduleEvents.Add(scheduleEvent);
            await AuditWriter.SaveNewWithAuditAsync(db, principal, "SCHEDULE_EVENT_CREATED", "ScheduleEvent",
                scheduleEvent, x => x.Id,
                new { classId, title = scheduleEvent.Title, type = scheduleEvent.Type.ToString(), scheduleEvent.StartsAt, scheduleEvent.EndsAt }, ct);
            await db.Entry(scheduleEvent).Reference(x => x.AcademicClass).LoadAsync(ct);
            await db.Entry(scheduleEvent.AcademicClass).Reference(x => x.Course).LoadAsync(ct);
            return Results.Created($"/classes/{classId}/schedule/{scheduleEvent.Id}", ResponseMappers.Schedule(scheduleEvent));
        });

        staff.MapPut("/classes/{classId:long}/schedule/{eventId:long}", async (
            long classId, long eventId, ScheduleEventRequest request, ClaimsPrincipal principal,
            GradingDbContext db, CancellationToken ct) =>
        {
            var validation = ValidateInterval(request);
            if (validation is not null) return Results.BadRequest(new { error = validation });
            var scheduleEvent = await db.ScheduleEvents.SingleOrDefaultAsync(
                x => x.Id == eventId && x.ClassId == classId, ct);
            if (scheduleEvent is null) return NotFound($"Schedule event not found in this class: {eventId}");
            if (await HasScheduleOverlap(db, classId, eventId, request, ct))
                return Conflict("Schedule event overlaps an existing event.");
            scheduleEvent.Title = request.Title.Trim();
            scheduleEvent.Type = request.Type!.Value;
            scheduleEvent.StartsAt = request.StartsAt!.Value;
            scheduleEvent.EndsAt = request.EndsAt!.Value;
            scheduleEvent.Room = Clean(request.Room);
            scheduleEvent.Description = Clean(request.Description);
            AuditWriter.Record(db, principal, "SCHEDULE_EVENT_UPDATED", "ScheduleEvent", eventId,
                new { classId, title = scheduleEvent.Title, type = scheduleEvent.Type.ToString(), scheduleEvent.StartsAt, scheduleEvent.EndsAt });
            await db.SaveChangesAsync(ct);
            await db.Entry(scheduleEvent).Reference(x => x.AcademicClass).LoadAsync(ct);
            await db.Entry(scheduleEvent.AcademicClass).Reference(x => x.Course).LoadAsync(ct);
            return Results.Ok(ResponseMappers.Schedule(scheduleEvent));
        });

        staff.MapDelete("/classes/{classId:long}/schedule/{eventId:long}", async (
            long classId, long eventId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var scheduleEvent = await db.ScheduleEvents.SingleOrDefaultAsync(
                x => x.Id == eventId && x.ClassId == classId, ct);
            if (scheduleEvent is null) return NotFound($"Schedule event not found in this class: {eventId}");
            db.ScheduleEvents.Remove(scheduleEvent);
            AuditWriter.Record(db, principal, "SCHEDULE_EVENT_DELETED", "ScheduleEvent", eventId,
                new { classId, title = scheduleEvent.Title });
            await db.SaveChangesAsync(ct);
            return Results.NoContent();
        });

        staff.MapPut("/assignments/{assignmentId:long}/deadline", async (
            long assignmentId, AssignmentDeadlineRequest request, ClaimsPrincipal principal,
            GradingDbContext db, CancellationToken ct) =>
        {
            var assignment = await db.Assignments.SingleOrDefaultAsync(x => x.Id == assignmentId, ct);
            if (assignment is null) return NotFound($"Assignment not found: {assignmentId}");
            if (assignment.ClassId is null) return Results.BadRequest(new { error = "Assign the assignment to a class before setting its deadline." });
            assignment.DueAt = request.DueAt;
            assignment.LatePenaltyPerDay = request.LatePenaltyPerDay;
            assignment.AllowLate = request.AllowLate;
            AuditWriter.Record(db, principal, "ASSIGNMENT_DEADLINE_UPDATED", "Assignment", assignmentId,
                new { classId = assignment.ClassId, dueAt = request.DueAt, request.LatePenaltyPerDay, request.AllowLate });
            await db.SaveChangesAsync(ct);
            return Results.Ok(new AssignmentScheduleResponse(assignment.Id, assignment.Title, assignment.Description,
                assignment.ClassId, assignment.DueAt, assignment.LatePenaltyPerDay, assignment.AllowLate));
        });
    }

    private static void MapAuditEndpoints(RouteGroupBuilder staff)
    {
        staff.MapGet("/audit-events", async (
            int? limit, string? actor, string? action, GradingDbContext db, CancellationToken ct) =>
        {
            var take = limit ?? 100;
            if (take is < 1 or > 500) return Results.BadRequest(new { error = "limit must be between 1 and 500." });
            var query = db.AuditEvents.AsNoTracking().AsQueryable();
            if (!string.IsNullOrWhiteSpace(actor))
            {
                var term = actor.Trim().ToLower();
                query = query.Where(x => x.Actor.ToLower().Contains(term));
            }
            if (!string.IsNullOrWhiteSpace(action))
            {
                var term = action.Trim().ToLower();
                query = query.Where(x => x.Action.ToLower().Contains(term));
            }
            var results = await query.OrderByDescending(x => x.OccurredAt).Take(take)
                .Select(x => new AuditEventResponse(x.Id, x.Actor, x.Action, x.EntityType, x.EntityId, x.Details, x.OccurredAt))
                .ToListAsync(ct);
            return Results.Ok(results);
        });
    }

    private static void MapReportEndpoints(RouteGroupBuilder staff)
    {
        staff.MapGet("/reports/dashboard", async (
            long? classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (classId.HasValue && !await db.Classes.AnyAsync(x => x.Id == classId.Value, ct))
                return NotFound("Class not found: " + classId.Value);
            var submissions = db.Submissions.AsNoTracking().AsQueryable();
            if (classId.HasValue) submissions = submissions.Where(x => x.Assignment.ClassId == classId.Value);
            var rows = await submissions.ToListAsync(ct);
            return Results.Ok(new DashboardResponse(
                rows.Count,
                rows.Count(x => x.Status == SubmissionStatus.SUBMITTED),
                rows.Count(x => x.Status == SubmissionStatus.GRADING),
                rows.Count(x => x.Status == SubmissionStatus.GRADED),
                rows.Count(x => x.Status == SubmissionStatus.FAILED),
                rows.LongCount(x => x.IsLate),
                rows.Where(x => x.Score.HasValue).Select(x => (double)x.Score!.Value).DefaultIfEmpty().Average(),
                await db.Students.LongCountAsync(ct),
                await db.Assignments.LongCountAsync(ct),
                await db.Classes.LongCountAsync(ct)));
        });

        staff.MapGet("/reports/score-distribution", async (
            long? classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (classId.HasValue && !await db.Classes.AnyAsync(x => x.Id == classId.Value, ct))
                return NotFound("Class not found: " + classId.Value);
            var query = db.Submissions.AsNoTracking().Where(x => x.Score != null);
            if (classId.HasValue) query = query.Where(x => x.Assignment.ClassId == classId.Value);
            var scores = await query.Select(x => x.Score!.Value).ToListAsync(ct);
            var ranges = new[] { "0-49", "50-59", "60-69", "70-79", "80-89", "90-100" };
            var bands = ranges.Select((range, index) => new ScoreBand(range, scores.LongCount(score =>
                index switch
                {
                    0 => score < 50,
                    1 => score is >= 50 and < 60,
                    2 => score is >= 60 and < 70,
                    3 => score is >= 70 and < 80,
                    4 => score is >= 80 and < 90,
                    _ => score >= 90
                }))).ToArray();
            return Results.Ok(new ScoreDistributionResponse(scores.Count, bands));
        });

        staff.MapGet("/reports/student-rankings", async (
            long? classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (classId.HasValue && !await db.Classes.AnyAsync(x => x.Id == classId.Value, ct))
                return NotFound("Class not found: " + classId.Value);
            var query = db.Submissions.AsNoTracking().Where(x => x.Score != null);
            if (classId.HasValue) query = query.Where(x => x.Assignment.ClassId == classId.Value);
            var rankings = await query.GroupBy(x => new { x.StudentId, x.Student.Name })
                .Select(group => new StudentRankingResponse(
                    group.Key.StudentId, group.Key.Name, group.LongCount(),
                    group.Average(x => (double)x.Score!.Value)))
                .OrderByDescending(x => x.AverageScore).ThenByDescending(x => x.GradedSubmissions)
                .ThenBy(x => x.StudentName).ToListAsync(ct);
            return Results.Ok(rankings);
        });

        staff.MapGet("/reports/submission-similarity", async (
            long assignmentId, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.Assignments.AnyAsync(x => x.Id == assignmentId, ct))
                return NotFound("Assignment not found.");
            var submissions = await db.Submissions.AsNoTracking().Where(x => x.AssignmentId == assignmentId)
                .OrderByDescending(x => x.SubmittedAt)
                .Select(x => new { x.Id, x.StudentId, StudentName = x.Student.Name, x.Content }).ToListAsync(ct);
            var results = new List<SimilarityResponse>();
            for (var firstIndex = 0; firstIndex < submissions.Count; firstIndex++)
            {
                var first = submissions[firstIndex];
                var firstTokens = GetTokens(first.Content);
                for (var secondIndex = firstIndex + 1; secondIndex < submissions.Count; secondIndex++)
                {
                    var second = submissions[secondIndex];
                    if (first.StudentId == second.StudentId) continue;
                    var secondTokens = GetTokens(second.Content);
                    if (firstTokens.Count == 0 || secondTokens.Count == 0) continue;
                    var shared = firstTokens.Intersect(secondTokens).Count();
                    var combined = firstTokens.Union(secondTokens).Count();
                    var similarity = (double)shared / combined;
                    if (similarity >= 0.30)
                        results.Add(new SimilarityResponse(first.Id, first.StudentId, first.StudentName,
                            second.Id, second.StudentId, second.StudentName, Math.Round(similarity * 1000) / 10));
                }
            }
            return Results.Ok(results);
        });

        staff.MapGet("/reports/submissions.csv", async (
            long? classId, GradingDbContext db, CancellationToken ct) =>
        {
            if (classId.HasValue && !await db.Classes.AnyAsync(x => x.Id == classId.Value, ct))
                return NotFound("Class not found: " + classId.Value);
            var query = db.Submissions.AsNoTracking().AsQueryable();
            if (classId.HasValue) query = query.Where(x => x.Assignment.ClassId == classId.Value);
            var records = await query.OrderByDescending(x => x.SubmittedAt)
                .Select(x => new
                {
                    x.Id, x.StudentId, StudentName = x.Student.Name, x.AssignmentId,
                    AssignmentTitle = x.Assignment.Title, x.Status, x.SubmittedAt, x.DueAtSnapshot,
                    Late = x.DueAtSnapshot != null && x.SubmittedAt > x.DueAtSnapshot,
                    x.RawScore, x.LatePenalty, x.Score, x.Feedback, x.GradedAt
                }).ToListAsync(ct);
            var csv = new StringBuilder();
            AppendCsvRow(csv, "submission_id", "student_id", "student_name", "assignment_id",
                "assignment_title", "status", "submitted_at", "due_at", "late", "raw_score",
                "late_penalty", "score", "feedback", "graded_at");
            foreach (var row in records)
                AppendCsvRow(csv, row.Id, row.StudentId, row.StudentName, row.AssignmentId, row.AssignmentTitle,
                    row.Status, row.SubmittedAt, row.DueAtSnapshot, row.Late, row.RawScore, row.LatePenalty,
                    row.Score, row.Feedback, row.GradedAt);
            var bytes = new UTF8Encoding(encoderShouldEmitUTF8Identifier: true).GetBytes(csv.ToString());
            return Results.File(bytes, "text/csv; charset=utf-8", "submission-report.csv");
        });
    }

    private static void MapQuestionEndpoints(RouteGroupBuilder staff)
    {
        staff.MapGet("/question-bank", async (
            string? search, QuestionType? type, GradingDbContext db, CancellationToken ct) =>
        {
            var query = db.Questions.AsNoTracking().Include(x => x.Options).AsQueryable();
            if (!string.IsNullOrWhiteSpace(search))
            {
                var term = search.Trim().ToLower();
                query = query.Where(x => x.Prompt.ToLower().Contains(term));
            }
            if (type.HasValue) query = query.Where(x => x.Type == type.Value);
            var questions = await query.OrderByDescending(x => x.Id).ToListAsync(ct);
            return Results.Ok(questions.Select(ResponseMappers.Question));
        });

        staff.MapPost("/question-bank", async (
            QuestionRequest request, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var options = request.Options ?? [];
            if (options.Any(string.IsNullOrWhiteSpace))
                return Results.BadRequest(new { error = "Question options cannot be blank." });
            options = options.Select(value => value.Trim()).ToList();
            var answer = Clean(request.ExpectedAnswer);
            if (request.Type == QuestionType.MULTIPLE_CHOICE)
            {
                if (options.Count < 2)
                    return Results.BadRequest(new { error = "Multiple-choice questions require at least two options." });
                if (options.Distinct(StringComparer.OrdinalIgnoreCase).Count() != options.Count)
                    return Results.BadRequest(new { error = "Multiple-choice options must be unique." });
                if (answer is null || options.All(option => !option.Equals(answer, StringComparison.OrdinalIgnoreCase)))
                    return Results.BadRequest(new { error = "The expected answer must match one of the options." });
            }
            else if (options.Count > 0)
                return Results.BadRequest(new { error = "Short-answer questions cannot have multiple-choice options." });

            var question = new QuestionBankItem
            {
                Prompt = request.Prompt.Trim(),
                Type = request.Type!.Value,
                ExpectedAnswer = answer,
                DefaultPoints = request.DefaultPoints,
                Options = options.Select((option, order) => new QuestionOption
                    { OptionOrder = order, OptionText = option }).ToList()
            };
            db.Questions.Add(question);
            await AuditWriter.SaveNewWithAuditAsync(db, principal, "QUESTION_CREATED", "QuestionBankItem", question,
                x => x.Id, new { type = question.Type.ToString(), question.DefaultPoints }, ct);
            return Results.Ok(ResponseMappers.Question(question));
        });

        staff.MapDelete("/question-bank/{questionId:long}", async (
            long questionId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var question = await db.Questions.FindAsync([questionId], ct);
            if (question is null) return NotFound($"Question not found: {questionId}");
            if (await db.ExamTemplateQuestions.AnyAsync(x => x.QuestionId == questionId, ct))
                return Conflict("Question is used by an exam template.");
            db.Questions.Remove(question);
            AuditWriter.Record(db, principal, "QUESTION_DELETED", "QuestionBankItem", questionId,
                new { type = question.Type.ToString() });
            await db.SaveChangesAsync(ct);
            return Results.NoContent();
        });

        staff.MapGet("/exam-templates", async (GradingDbContext db, CancellationToken ct) =>
        {
            var templates = await db.ExamTemplates.AsNoTracking().OrderByDescending(x => x.CreatedAt)
                .Select(x => new ExamTemplateResponse(x.Id, x.Title, x.Description, x.CreatedAt, x.Questions.Count))
                .ToListAsync(ct);
            return Results.Ok(templates);
        });

        staff.MapPost("/exam-templates", async (
            ExamTemplateRequest request, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var exam = new ExamTemplate
            {
                Title = request.Title.Trim(), Description = Clean(request.Description), CreatedAt = DateTimeOffset.UtcNow
            };
            db.ExamTemplates.Add(exam);
            await AuditWriter.SaveNewWithAuditAsync(db, principal, "EXAM_TEMPLATE_CREATED", "ExamTemplate", exam,
                x => x.Id, new { title = exam.Title }, ct);
            return Results.Ok(new ExamTemplateResponse(exam.Id, exam.Title, exam.Description, exam.CreatedAt, 0));
        });

        staff.MapDelete("/exam-templates/{templateId:long}", async (
            long templateId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            var exam = await db.ExamTemplates.Include(x => x.Questions)
                .SingleOrDefaultAsync(x => x.Id == templateId, ct);
            if (exam is null) return NotFound($"Exam template not found: {templateId}");
            var count = exam.Questions.Count;
            db.ExamTemplates.Remove(exam);
            AuditWriter.Record(db, principal, "EXAM_TEMPLATE_DELETED", "ExamTemplate", templateId,
                new { title = exam.Title, questionCount = count });
            await db.SaveChangesAsync(ct);
            return Results.NoContent();
        });

        staff.MapGet("/exam-templates/{templateId:long}", async (
            long templateId, GradingDbContext db, CancellationToken ct) =>
        {
            var exam = await GetExam(db, templateId, ct);
            return exam is null ? NotFound($"Exam template not found: {templateId}")
                : Results.Ok(ResponseMappers.Exam(exam));
        });

        staff.MapPost("/exam-templates/{templateId:long}/questions", async (
            long templateId, AddQuestionRequest request, ClaimsPrincipal principal,
            GradingDbContext db, CancellationToken ct) =>
        {
            var exam = await db.ExamTemplates.FindAsync([templateId], ct);
            if (exam is null) return NotFound($"Exam template not found: {templateId}");
            var question = await db.Questions.FindAsync([request.QuestionId], ct);
            if (question is null) return NotFound($"Question not found: {request.QuestionId}");
            if (await db.ExamTemplateQuestions.AnyAsync(
                    x => x.ExamTemplateId == templateId && x.QuestionId == question.Id, ct))
                return Conflict("Question is already in this exam template.");
            var position = await db.ExamTemplateQuestions.Where(x => x.ExamTemplateId == templateId)
                .Select(x => (int?)x.Position).MaxAsync(ct) ?? 0;
            db.ExamTemplateQuestions.Add(new ExamTemplateQuestion
            {
                ExamTemplateId = templateId, QuestionId = question.Id, Position = position + 1, Points = request.Points
            });
            AuditWriter.Record(db, principal, "QUESTION_ADDED_TO_EXAM_TEMPLATE", "ExamTemplate", templateId,
                new { questionId = question.Id, position = position + 1, points = request.Points });
            await db.SaveChangesAsync(ct);
            var result = await GetExam(db, templateId, ct);
            return Results.Ok(ResponseMappers.Exam(result!));
        });

        staff.MapDelete("/exam-templates/{templateId:long}/questions/{questionId:long}", async (
            long templateId, long questionId, ClaimsPrincipal principal, GradingDbContext db, CancellationToken ct) =>
        {
            if (!await db.ExamTemplates.AnyAsync(x => x.Id == templateId, ct))
                return NotFound($"Exam template not found: {templateId}");
            var item = await db.ExamTemplateQuestions.SingleOrDefaultAsync(
                x => x.ExamTemplateId == templateId && x.QuestionId == questionId, ct);
            if (item is null) return NotFound("Question is not part of this exam template.");
            db.ExamTemplateQuestions.Remove(item);
            AuditWriter.Record(db, principal, "QUESTION_REMOVED_FROM_EXAM_TEMPLATE", "ExamTemplate", templateId,
                new { questionId });
            await db.SaveChangesAsync(ct);
            var result = await GetExam(db, templateId, ct);
            return Results.Ok(ResponseMappers.Exam(result!));
        });
    }

    private static async Task<ExamTemplate?> GetExam(GradingDbContext db, long id, CancellationToken ct) =>
        await db.ExamTemplates.AsNoTracking()
            .Include(x => x.Questions).ThenInclude(x => x.Question).ThenInclude(x => x.Options)
            .SingleOrDefaultAsync(x => x.Id == id, ct);

    private static HashSet<string> GetTokens(string content) =>
        Regex.Matches(content.ToLowerInvariant(), @"[\p{L}\p{N}]+")
            .Select(match => match.Value).Where(token => token.Length >= 3).ToHashSet(StringComparer.Ordinal);

    private static void AppendCsvRow(StringBuilder csv, params object?[] values)
    {
        for (var i = 0; i < values.Length; i++)
        {
            if (i > 0) csv.Append(',');
            var text = Convert.ToString(values[i], CultureInfo.InvariantCulture) ?? "";
            var trimmed = text.TrimStart();
            if (trimmed.Length > 0 && "=+-@".Contains(trimmed[0])) text = "'" + text;
            csv.Append('"').Append(text.Replace("\"", "\"\"", StringComparison.Ordinal)).Append('"');
        }
        csv.Append("\r\n");
    }

    private static string? ValidateInterval(ScheduleEventRequest request)
    {
        if (request.StartsAt is null || request.EndsAt is null) return null;
        return request.StartsAt >= request.EndsAt ? "Event end time must be after its start time." : null;
    }

    private static async Task<bool> HasScheduleOverlap(
        GradingDbContext db, long classId, long? excludedId, ScheduleEventRequest request, CancellationToken ct) =>
        await db.ScheduleEvents.AnyAsync(x => x.ClassId == classId
            && (!excludedId.HasValue || x.Id != excludedId.Value)
            && x.StartsAt < request.EndsAt && x.EndsAt > request.StartsAt, ct);

    private static bool CanAccessStudent(ClaimsPrincipal principal, long studentId) =>
        !principal.IsInRole(nameof(UserRole.STUDENT)) || StudentId(principal) == studentId;

    private static long? StudentId(ClaimsPrincipal principal) =>
        long.TryParse(principal.FindFirstValue("studentId"), out var studentId) ? studentId : null;

    private static long AccountId(ClaimsPrincipal principal) =>
        long.TryParse(principal.FindFirstValue(ClaimTypes.NameIdentifier), out var accountId)
            ? accountId
            : throw new InvalidOperationException("Authenticated account has no ID claim.");

    private static SessionResponse ToSessionResponse(UserAccount account) =>
        new(account.Username, account.DisplayName, account.Role, account.StudentId);

    private static IResult NotFound(string message) => Results.Json(new { error = message }, statusCode: 404);
    private static IResult Conflict(string message) => Results.Json(new { error = message }, statusCode: 409);

    private static string? Clean(string? value) => string.IsNullOrWhiteSpace(value) ? null : value.Trim();
}
