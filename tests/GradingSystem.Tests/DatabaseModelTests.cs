using GradingSystem.Data;
using GradingSystem.Models;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Metadata;
using Xunit;

namespace GradingSystem.Tests;

public sealed class DatabaseModelTests
{
    [Fact]
    public void EntityMappingsMatchTheExistingPostgresSchema()
    {
        var options = new DbContextOptionsBuilder<GradingDbContext>()
            .UseNpgsql("Host=localhost;Database=grading_db;Username=grading;Password=grading")
            .UseSnakeCaseNamingConvention()
            .Options;
        using var db = new GradingDbContext(options);
        var submission = db.Model.FindEntityType(typeof(Submission))!;
        var submissionsTable = StoreObjectIdentifier.Table("submissions", null);
        var assignment = db.Model.FindEntityType(typeof(Assignment))!;
        var assignmentsTable = StoreObjectIdentifier.Table("assignments", null);
        var optionsEntity = db.Model.FindEntityType(typeof(QuestionOption))!;

        Assert.Equal("submissions", submission.GetTableName());
        Assert.Equal("due_at_snapshot", submission.FindProperty(nameof(Submission.DueAtSnapshot))!.GetColumnName(submissionsTable));
        Assert.Null(submission.FindProperty(nameof(Submission.IsLate)));
        Assert.Equal("class_id", assignment.FindProperty(nameof(Assignment.ClassId))!.GetColumnName(assignmentsTable));
        Assert.Equal("question_options", optionsEntity.GetTableName());
        Assert.Equal(2, optionsEntity.FindPrimaryKey()!.Properties.Count);
    }
}