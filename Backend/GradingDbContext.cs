using GradingSystem.Models;
using Microsoft.EntityFrameworkCore;

namespace GradingSystem.Data;

public sealed class GradingDbContext(DbContextOptions<GradingDbContext> options) : DbContext(options)
{
    public DbSet<Student> Students => Set<Student>();
    public DbSet<Assignment> Assignments => Set<Assignment>();
    public DbSet<Submission> Submissions => Set<Submission>();
    public DbSet<Course> Courses => Set<Course>();
    public DbSet<AcademicClass> Classes => Set<AcademicClass>();
    public DbSet<Teacher> Teachers => Set<Teacher>();
    public DbSet<ClassEnrollment> Enrollments => Set<ClassEnrollment>();
    public DbSet<TeachingAssignment> TeachingAssignments => Set<TeachingAssignment>();
    public DbSet<ScheduleEvent> ScheduleEvents => Set<ScheduleEvent>();
    public DbSet<UserAccount> UserAccounts => Set<UserAccount>();
    public DbSet<AuditEvent> AuditEvents => Set<AuditEvent>();
    public DbSet<QuestionBankItem> Questions => Set<QuestionBankItem>();
    public DbSet<QuestionOption> QuestionOptions => Set<QuestionOption>();
    public DbSet<ExamTemplate> ExamTemplates => Set<ExamTemplate>();
    public DbSet<ExamTemplateQuestion> ExamTemplateQuestions => Set<ExamTemplateQuestion>();

    protected override void OnModelCreating(ModelBuilder model)
    {
        model.Entity<Student>(entity =>
        {
            entity.ToTable("students");
            entity.Property(x => x.Name).IsRequired();
        });
        model.Entity<Course>(entity =>
        {
            entity.ToTable("courses");
            entity.HasIndex(x => x.Code).IsUnique();
            entity.Property(x => x.Code).HasMaxLength(30).IsRequired();
            entity.Property(x => x.Name).IsRequired();
            entity.Property(x => x.Description).HasColumnType("text");
        });
        model.Entity<AcademicClass>(entity =>
        {
            entity.ToTable("academic_classes");
            entity.HasIndex(x => new { x.CourseId, x.ClassCode }).IsUnique();
            entity.Property(x => x.ClassCode).HasColumnName("class_code").HasMaxLength(40).IsRequired();
            entity.Property(x => x.AcademicYear).HasMaxLength(20).IsRequired();
            entity.Property(x => x.Term).HasMaxLength(40).IsRequired();
            entity.Property(x => x.Name).IsRequired();
            entity.HasOne(x => x.Course).WithMany(x => x.Classes).HasForeignKey(x => x.CourseId)
                .HasConstraintName("fk_academic_classes_course_id_courses_id");
        });
        model.Entity<Teacher>(entity =>
        {
            entity.ToTable("teachers");
            entity.HasIndex(x => x.Email).IsUnique();
            entity.Property(x => x.Email).HasMaxLength(254).IsRequired();
            entity.Property(x => x.FullName).IsRequired();
        });
        model.Entity<Assignment>(entity =>
        {
            entity.ToTable("assignments");
            entity.Property(x => x.Title).IsRequired();
            entity.Property(x => x.Description).HasColumnType("text").IsRequired();
            entity.Property(x => x.LatePenaltyPerDay).HasDefaultValue(0);
            entity.Property(x => x.AllowLate).HasDefaultValue(true);
            entity.HasOne(x => x.AcademicClass).WithMany(x => x.Assignments).HasForeignKey(x => x.ClassId)
                .HasConstraintName("fk_assignments_class_id_academic_classes_id");
        });
        model.Entity<Submission>(entity =>
        {
            entity.ToTable("submissions");
            entity.Property(x => x.Content).HasColumnType("text").IsRequired();
            entity.Property(x => x.Status).HasConversion<string>().HasMaxLength(30).IsRequired();
            entity.Property(x => x.LatePenaltyPerDaySnapshot).HasDefaultValue(0);
            entity.Property(x => x.AllowLateSnapshot).HasDefaultValue(true);
            entity.Property(x => x.LatePenalty).HasDefaultValue(0);
            entity.Ignore(x => x.IsLate);
            entity.HasOne(x => x.Student).WithMany(x => x.Submissions).HasForeignKey(x => x.StudentId)
                .HasConstraintName("fk_submissions_student_id_students_id");
            entity.HasOne(x => x.Assignment).WithMany(x => x.Submissions).HasForeignKey(x => x.AssignmentId)
                .HasConstraintName("fk_submissions_assignment_id_assignments_id");
        });
        model.Entity<ClassEnrollment>(entity =>
        {
            entity.ToTable("class_enrollments");
            entity.HasIndex(x => new { x.ClassId, x.StudentId }).IsUnique();
            entity.HasOne(x => x.AcademicClass).WithMany(x => x.Enrollments).HasForeignKey(x => x.ClassId)
                .HasConstraintName("fk_class_enrollments_class_id_academic_classes_id");
            entity.HasOne(x => x.Student).WithMany(x => x.Enrollments).HasForeignKey(x => x.StudentId)
                .HasConstraintName("fk_class_enrollments_student_id_students_id");
        });
        model.Entity<TeachingAssignment>(entity =>
        {
            entity.ToTable("teaching_assignments");
            entity.HasIndex(x => new { x.ClassId, x.TeacherId }).IsUnique();
            entity.HasOne(x => x.AcademicClass).WithMany(x => x.TeachingAssignments).HasForeignKey(x => x.ClassId)
                .HasConstraintName("fk_teaching_assignments_class_id_academic_classes_id");
            entity.HasOne(x => x.Teacher).WithMany(x => x.TeachingAssignments).HasForeignKey(x => x.TeacherId)
                .HasConstraintName("fk_teaching_assignments_teacher_id_teachers_id");
        });
        model.Entity<ScheduleEvent>(entity =>
        {
            entity.ToTable("schedule_events");
            entity.Property(x => x.Title).IsRequired();
            entity.Property(x => x.Type).HasConversion<string>().HasMaxLength(20).IsRequired();
            entity.Property(x => x.Description).HasColumnType("text");
            entity.HasOne(x => x.AcademicClass).WithMany(x => x.ScheduleEvents).HasForeignKey(x => x.ClassId)
                .HasConstraintName("fk_schedule_events_class_id_academic_classes_id");
        });
        model.Entity<UserAccount>(entity =>
        {
            entity.ToTable("user_accounts");
            entity.HasIndex(x => x.Username).IsUnique().HasDatabaseName("uk_user_account_username");
            entity.HasIndex(x => x.StudentId).IsUnique().HasDatabaseName("uk_user_account_student");
            entity.Property(x => x.Username).HasMaxLength(50).IsRequired();
            entity.Property(x => x.DisplayName).HasMaxLength(120).IsRequired();
            entity.Property(x => x.PasswordHash).HasColumnName("password_hash").HasMaxLength(100).IsRequired();
            entity.Property(x => x.Role).HasConversion<string>().HasMaxLength(20).IsRequired();
            entity.Property(x => x.Enabled).HasDefaultValue(true);
            entity.HasOne(x => x.Student).WithOne().HasForeignKey<UserAccount>(x => x.StudentId)
                .HasConstraintName("fk_user_accounts_student_id_students_id");
        });
        model.Entity<AuditEvent>(entity =>
        {
            entity.ToTable("audit_events");
            entity.Property(x => x.Actor).HasMaxLength(120).IsRequired();
            entity.Property(x => x.Action).HasMaxLength(80).IsRequired();
            entity.Property(x => x.EntityType).HasMaxLength(80).IsRequired();
            entity.Property(x => x.EntityId).HasMaxLength(80).IsRequired();
            entity.Property(x => x.Details).HasColumnType("text").IsRequired();
            entity.HasIndex(x => x.OccurredAt).HasDatabaseName("idx_audit_event_time");
            entity.HasIndex(x => new { x.EntityType, x.EntityId }).HasDatabaseName("idx_audit_event_entity");
        });
        model.Entity<QuestionBankItem>(entity =>
        {
            entity.ToTable("question_bank_items");
            entity.Property(x => x.Prompt).HasColumnType("text").IsRequired();
            entity.Property(x => x.Type).HasConversion<string>().HasMaxLength(30).IsRequired();
            entity.Property(x => x.ExpectedAnswer).HasColumnType("text");
        });
        model.Entity<QuestionOption>(entity =>
        {
            entity.ToTable("question_options");
            entity.HasKey(x => new { x.QuestionId, x.OptionOrder });
            entity.Property(x => x.OptionOrder).HasColumnName("option_order");
            entity.Property(x => x.OptionText).HasColumnName("option_text").HasColumnType("text").IsRequired();
            entity.HasOne(x => x.Question).WithMany(x => x.Options).HasForeignKey(x => x.QuestionId)
                .OnDelete(DeleteBehavior.Cascade);
        });
        model.Entity<ExamTemplate>(entity =>
        {
            entity.ToTable("exam_templates");
            entity.Property(x => x.Title).HasMaxLength(160).IsRequired();
            entity.Property(x => x.Description).HasColumnType("text");
        });
        model.Entity<ExamTemplateQuestion>(entity =>
        {
            entity.ToTable("exam_template_questions");
            entity.HasIndex(x => new { x.ExamTemplateId, x.QuestionId }).IsUnique().HasDatabaseName("uk_exam_question");
            entity.HasIndex(x => new { x.ExamTemplateId, x.Position }).IsUnique().HasDatabaseName("uk_exam_position");
            entity.HasOne(x => x.ExamTemplate).WithMany(x => x.Questions).HasForeignKey(x => x.ExamTemplateId)
                .HasConstraintName("fk_exam_template_questions_exam_template_id_exam_templates_id")
                .OnDelete(DeleteBehavior.Cascade);
            entity.HasOne(x => x.Question).WithMany(x => x.ExamQuestions).HasForeignKey(x => x.QuestionId)
                .HasConstraintName("fk_exam_template_questions_question_id_question_bank_items_id");
        });
    }
}
