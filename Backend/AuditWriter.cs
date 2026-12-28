using System.Security.Claims;
using System.Text.Json;
using GradingSystem.Data;
using GradingSystem.Models;
using Microsoft.EntityFrameworkCore;

namespace GradingSystem.Services;

public static class AuditWriter
{
    public static async Task SaveNewWithAuditAsync<T>(
        GradingDbContext db, ClaimsPrincipal? principal, string action, string entityType,
        T entity, Func<T, object> id, object details, CancellationToken cancellationToken)
    {
        await using var transaction = await db.Database.BeginTransactionAsync(cancellationToken);
        await db.SaveChangesAsync(cancellationToken);
        Record(db, principal, action, entityType, id(entity), details);
        await db.SaveChangesAsync(cancellationToken);
        await transaction.CommitAsync(cancellationToken);
    }

    public static void Record(
        GradingDbContext db, ClaimsPrincipal? principal, string action, string entityType, object entityId,
        object details, bool system = false)
    {
        db.AuditEvents.Add(new AuditEvent
        {
            Actor = system ? "system" : principal?.Identity?.Name ?? "unauthenticated",
            Action = action,
            EntityType = entityType,
            EntityId = Convert.ToString(entityId, System.Globalization.CultureInfo.InvariantCulture) ?? "",
            Details = JsonSerializer.Serialize(details),
            OccurredAt = DateTimeOffset.UtcNow
        });
    }
}

public static class ResponseMappers
{
    public static AssignmentResponse Assignment(Assignment a) =>
        new(a.Id, a.Title, a.Description, a.ClassId, a.DueAt, a.LatePenaltyPerDay, a.AllowLate);

    public static SubmissionResponse Submission(Submission s) =>
        new(s.Id, s.AssignmentId, s.StudentId, s.Content, s.SubmittedAt, s.Status, s.Score,
            s.RawScore, s.LatePenalty, s.IsLate, s.DueAtSnapshot, s.Feedback, s.GradedAt);

    public static CourseResponse Course(Course c) => new(c.Id, c.Code, c.Name, c.Description);

    public static ClassResponse Class(AcademicClass c) =>
        new(c.Id, c.CourseId, c.Course.Code, c.ClassCode, c.Name, c.Term, c.AcademicYear);

    public static ScheduleEventResponse Schedule(ScheduleEvent e) =>
        new(e.Id, e.ClassId, e.AcademicClass.ClassCode, e.AcademicClass.Course.Code, e.Title,
            e.Type, e.StartsAt, e.EndsAt, e.Room, e.Description);

    public static QuestionResponse Question(QuestionBankItem q) =>
        new(q.Id, q.Prompt, q.Type, q.Options.OrderBy(o => o.OptionOrder).Select(o => o.OptionText).ToArray(),
            q.ExpectedAnswer, q.DefaultPoints);

    public static ExamTemplateDetailResponse Exam(ExamTemplate exam) =>
        new(exam.Id, exam.Title, exam.Description, exam.CreatedAt,
            exam.Questions.OrderBy(q => q.Position).Select(q => new ExamQuestionResponse(
                q.QuestionId, q.Question.Prompt, q.Question.Type,
                q.Question.Options.OrderBy(o => o.OptionOrder).Select(o => o.OptionText).ToArray(),
                q.Question.ExpectedAnswer, q.Position, q.Points)).ToArray());
}
