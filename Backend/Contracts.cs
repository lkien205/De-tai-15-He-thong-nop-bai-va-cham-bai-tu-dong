using System.ComponentModel.DataAnnotations;
using GradingSystem.Models;

namespace GradingSystem;

public sealed record CreateSubmissionRequest(
    [property: Range(1, long.MaxValue)] long StudentId,
    [property: Required, MinLength(1)] string Content);
public sealed record ManualGradeRequest(
    [property: Range(0, 100)] int Score,
    [property: Required, MinLength(1)] string Feedback);
public sealed record AssignmentResponse(
    long Id, string Title, string Description, long? ClassId, DateTimeOffset? DueAt,
    int LatePenaltyPerDay, bool AllowLate);
public sealed record StudentResponse(long Id, string Name, long SubmissionCount);
public sealed record SubmissionResponse(
    long Id, long AssignmentId, long StudentId, string Content, DateTimeOffset SubmittedAt,
    SubmissionStatus Status, int? Score, int? RawScore, int LatePenalty, bool Late,
    DateTimeOffset? DueAt, string? Feedback, DateTimeOffset? GradedAt);
public sealed record SubmissionPageResponse(
    IReadOnlyList<SubmissionResponse> Submissions, int Page, int Size, long TotalElements, int TotalPages);
public sealed record AssignmentDeadlineRequest(
    [property: Required] DateTimeOffset? DueAt,
    [property: Range(0, 100)] int LatePenaltyPerDay,
    bool AllowLate);
public sealed record ScheduleEventRequest(
    [property: Required, MinLength(1)] string Title,
    [property: Required] ScheduleEventType? Type,
    [property: Required] DateTimeOffset? StartsAt,
    [property: Required] DateTimeOffset? EndsAt,
    string? Room, string? Description);
public sealed record GradingRequest(long SubmissionId);
public sealed record GradingResult(
    long SubmissionId, long StudentId, long AssignmentId, SubmissionStatus Status,
    int? Score, int? RawScore, int LatePenalty, bool Late, string? Feedback, DateTimeOffset? GradedAt);

public sealed record CourseRequest(
    [property: Required, MinLength(1)] string Code,
    [property: Required, MinLength(1)] string Name, string? Description);
public sealed record CourseResponse(long Id, string Code, string Name, string? Description);
public sealed record ClassRequest(
    [property: Range(1, long.MaxValue)] long CourseId,
    [property: Required, MinLength(1)] string ClassCode,
    [property: Required, MinLength(1)] string Name,
    [property: Required, MinLength(1)] string Term,
    [property: Required, MinLength(1)] string AcademicYear);
public sealed record ClassResponse(
    long Id, long CourseId, string CourseCode, string ClassCode, string Name, string Term, string AcademicYear);
public sealed record TeacherRequest(
    [property: Required, MinLength(1)] string FullName,
    [property: Required, EmailAddress] string Email);
public sealed record TeacherResponse(long Id, string FullName, string Email);
public sealed record RosterStudentResponse(long StudentId, string Name, DateTimeOffset EnrolledAt);
public sealed record TeachingAssignmentResponse(long TeacherId, string FullName, string Email, DateTimeOffset AssignedAt);
public sealed record ClassAssignmentResponse(long Id, string Title, string Description);
public sealed record AssignmentLinkRequest([property: Range(1, long.MaxValue)] long AssignmentId);

public sealed record ScheduleEventResponse(
    long Id, long ClassId, string ClassCode, string CourseCode, string Title, ScheduleEventType Type,
    DateTimeOffset StartsAt, DateTimeOffset EndsAt, string? Room, string? Description);
public sealed record AssignmentScheduleResponse(
    long Id, string Title, string Description, long? ClassId, DateTimeOffset? DueAt,
    int LatePenaltyPerDay, bool AllowLate);

public sealed record LoginRequest(
    [property: Required, MinLength(1)] string Username,
    [property: Required, MinLength(1)] string Password);
public sealed record ChangePasswordRequest(
    [property: Required, MinLength(1)] string CurrentPassword,
    [property: Required, MinLength(8), MaxLength(72)] string NewPassword,
    [property: Required, MinLength(1)] string ConfirmPassword);
public sealed record SessionResponse(string Username, string DisplayName, UserRole Role, long? StudentId);
public sealed record CsrfResponse(string HeaderName, string Token);

public sealed record QuestionRequest(
    [property: Required, MinLength(1)] string Prompt,
    [property: Required] QuestionType? Type,
    List<string>? Options,
    string? ExpectedAnswer,
    [property: Range(1, 100)] int DefaultPoints);
public sealed record QuestionResponse(
    long Id, string Prompt, QuestionType Type, IReadOnlyList<string> Options, string? ExpectedAnswer, int DefaultPoints);
public sealed record ExamTemplateRequest(
    [property: Required, MinLength(1), MaxLength(160)] string Title, string? Description);
public sealed record ExamTemplateResponse(
    long Id, string Title, string? Description, DateTimeOffset CreatedAt, int QuestionCount);
public sealed record AddQuestionRequest(
    [property: Range(1, long.MaxValue)] long QuestionId,
    [property: Range(1, 100)] int Points);
public sealed record ExamTemplateDetailResponse(
    long Id, string Title, string? Description, DateTimeOffset CreatedAt,
    IReadOnlyList<ExamQuestionResponse> Questions);
public sealed record ExamQuestionResponse(
    long QuestionId, string Prompt, QuestionType Type, IReadOnlyList<string> Options,
    string? ExpectedAnswer, int Position, int Points);
public sealed record AuditEventResponse(
    long Id, string Actor, string Action, string EntityType, string EntityId, string Details, DateTimeOffset OccurredAt);
public sealed record DashboardResponse(
    long TotalSubmissions, long SubmittedSubmissions, long GradingSubmissions, long GradedSubmissions,
    long FailedSubmissions, long LateSubmissions, double AverageScore, long TotalStudents,
    long TotalAssignments, long TotalClasses);
public sealed record ScoreBand(string Range, long Count);
public sealed record ScoreDistributionResponse(long GradedSubmissions, IReadOnlyList<ScoreBand> Bands);
public sealed record StudentRankingResponse(long StudentId, string StudentName, long GradedSubmissions, double AverageScore);
public sealed record SimilarityResponse(
    long FirstSubmissionId, long FirstStudentId, string FirstStudentName,
    long SecondSubmissionId, long SecondStudentId, string SecondStudentName, double SimilarityPercent);
