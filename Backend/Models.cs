namespace GradingSystem.Models;

public enum UserRole { STUDENT, TEACHER, ADMIN }
public enum SubmissionStatus { SUBMITTED, GRADING, GRADED, FAILED }
public enum QuestionType { MULTIPLE_CHOICE, SHORT_ANSWER }
public enum ScheduleEventType { CLASS, EXAM, OTHER }

public sealed class Student
{
    public long Id { get; set; }
    public string Name { get; set; } = "";
    public ICollection<ClassEnrollment> Enrollments { get; set; } = new List<ClassEnrollment>();
    public ICollection<Submission> Submissions { get; set; } = new List<Submission>();
}

public sealed class Assignment
{
    public long Id { get; set; }
    public string Title { get; set; } = "";
    public string Description { get; set; } = "";
    public long? ClassId { get; set; }
    public AcademicClass? AcademicClass { get; set; }
    public DateTimeOffset? DueAt { get; set; }
    public int LatePenaltyPerDay { get; set; }
    public bool AllowLate { get; set; } = true;
    public ICollection<Submission> Submissions { get; set; } = new List<Submission>();
}

public sealed class Submission
{
    public long Id { get; set; }
    public long AssignmentId { get; set; }
    public Assignment Assignment { get; set; } = null!;
    public long StudentId { get; set; }
    public Student Student { get; set; } = null!;
    public string Content { get; set; } = "";
    public DateTimeOffset SubmittedAt { get; set; }
    public DateTimeOffset? DueAtSnapshot { get; set; }
    public int LatePenaltyPerDaySnapshot { get; set; }
    public bool AllowLateSnapshot { get; set; } = true;
    public SubmissionStatus Status { get; set; }
    public int? Score { get; set; }
    public int? RawScore { get; set; }
    public int LatePenalty { get; set; }
    public string? Feedback { get; set; }
    public DateTimeOffset? GradedAt { get; set; }
    public bool IsLate => DueAtSnapshot.HasValue && SubmittedAt > DueAtSnapshot.Value;

    public void SetResult(int rawScore, int latePenalty, string feedback)
    {
        RawScore = rawScore;
        LatePenalty = latePenalty;
        Score = Math.Max(0, rawScore - latePenalty);
        Feedback = feedback;
        Status = SubmissionStatus.GRADED;
        GradedAt = DateTimeOffset.UtcNow;
    }
}

public sealed class Course
{
    public long Id { get; set; }
    public string Code { get; set; } = "";
    public string Name { get; set; } = "";
    public string? Description { get; set; }
    public ICollection<AcademicClass> Classes { get; set; } = new List<AcademicClass>();
}

public sealed class AcademicClass
{
    public long Id { get; set; }
    public long CourseId { get; set; }
    public Course Course { get; set; } = null!;
    public string ClassCode { get; set; } = "";
    public string Name { get; set; } = "";
    public string Term { get; set; } = "";
    public string AcademicYear { get; set; } = "";
    public ICollection<ClassEnrollment> Enrollments { get; set; } = new List<ClassEnrollment>();
    public ICollection<TeachingAssignment> TeachingAssignments { get; set; } = new List<TeachingAssignment>();
    public ICollection<ScheduleEvent> ScheduleEvents { get; set; } = new List<ScheduleEvent>();
    public ICollection<Assignment> Assignments { get; set; } = new List<Assignment>();
}

public sealed class Teacher
{
    public long Id { get; set; }
    public string FullName { get; set; } = "";
    public string Email { get; set; } = "";
    public ICollection<TeachingAssignment> TeachingAssignments { get; set; } = new List<TeachingAssignment>();
}

public sealed class ClassEnrollment
{
    public long Id { get; set; }
    public long ClassId { get; set; }
    public AcademicClass AcademicClass { get; set; } = null!;
    public long StudentId { get; set; }
    public Student Student { get; set; } = null!;
    public DateTimeOffset EnrolledAt { get; set; }
    public bool Active { get; set; }
}

public sealed class TeachingAssignment
{
    public long Id { get; set; }
    public long ClassId { get; set; }
    public AcademicClass AcademicClass { get; set; } = null!;
    public long TeacherId { get; set; }
    public Teacher Teacher { get; set; } = null!;
    public DateTimeOffset AssignedAt { get; set; }
}

public sealed class ScheduleEvent
{
    public long Id { get; set; }
    public long ClassId { get; set; }
    public AcademicClass AcademicClass { get; set; } = null!;
    public string Title { get; set; } = "";
    public ScheduleEventType Type { get; set; }
    public DateTimeOffset StartsAt { get; set; }
    public DateTimeOffset EndsAt { get; set; }
    public string? Room { get; set; }
    public string? Description { get; set; }
}

public sealed class UserAccount
{
    public long Id { get; set; }
    public string Username { get; set; } = "";
    public string DisplayName { get; set; } = "";
    public string PasswordHash { get; set; } = "";
    public UserRole Role { get; set; }
    public bool Enabled { get; set; } = true;
    public long? StudentId { get; set; }
    public Student? Student { get; set; }
}

public sealed class AuditEvent
{
    public long Id { get; set; }
    public string Actor { get; set; } = "";
    public string Action { get; set; } = "";
    public string EntityType { get; set; } = "";
    public string EntityId { get; set; } = "";
    public string Details { get; set; } = "";
    public DateTimeOffset OccurredAt { get; set; }
}

public sealed class QuestionBankItem
{
    public long Id { get; set; }
    public string Prompt { get; set; } = "";
    public QuestionType Type { get; set; }
    public string? ExpectedAnswer { get; set; }
    public int DefaultPoints { get; set; }
    public ICollection<QuestionOption> Options { get; set; } = new List<QuestionOption>();
    public ICollection<ExamTemplateQuestion> ExamQuestions { get; set; } = new List<ExamTemplateQuestion>();
}

public sealed class QuestionOption
{
    public long QuestionId { get; set; }
    public QuestionBankItem Question { get; set; } = null!;
    public int OptionOrder { get; set; }
    public string OptionText { get; set; } = "";
}

public sealed class ExamTemplate
{
    public long Id { get; set; }
    public string Title { get; set; } = "";
    public string? Description { get; set; }
    public DateTimeOffset CreatedAt { get; set; }
    public ICollection<ExamTemplateQuestion> Questions { get; set; } = new List<ExamTemplateQuestion>();
}

public sealed class ExamTemplateQuestion
{
    public long Id { get; set; }
    public long ExamTemplateId { get; set; }
    public ExamTemplate ExamTemplate { get; set; } = null!;
    public long QuestionId { get; set; }
    public QuestionBankItem Question { get; set; } = null!;
    public int Position { get; set; }
    public int Points { get; set; }
}
