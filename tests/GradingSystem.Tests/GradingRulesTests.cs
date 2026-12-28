using GradingSystem.Models;
using GradingSystem.Services;
using Xunit;

namespace GradingSystem.Tests;

public sealed class GradingRulesTests
{
    [Theory]
    [InlineData("", 30)]
    [InlineData("1234567890", 31)]
    [InlineData("Giải thích thuật toán", 52)]
    public void SimulateScoreAppliesLengthAndKeywordRules(string content, int expected)
    {
        Assert.Equal(expected, GradingRules.SimulateScore(content));
    }

    [Fact]
    public void SimulateScoreNeverExceedsOneHundred()
    {
        Assert.Equal(100, GradingRules.SimulateScore(new string('x', 500) + " thuật toán giải thích ví dụ kết quả code test"));
    }

    [Fact]
    public void LatePenaltyRoundsAnyPartialDayUp()
    {
        var dueAt = DateTimeOffset.Parse("2026-12-01T10:00:00Z");
        var submission = new Submission
        {
            SubmittedAt = dueAt.AddSeconds(1),
            DueAtSnapshot = dueAt,
            LatePenaltyPerDaySnapshot = 5
        };

        Assert.Equal(5, GradingRules.CalculateLatePenalty(submission, 80));
    }

    [Fact]
    public void LatePenaltyStopsAtRawScoreAndDoesNotLowerScoreBelowZero()
    {
        var dueAt = DateTimeOffset.Parse("2026-12-01T10:00:00Z");
        var submission = new Submission
        {
            SubmittedAt = dueAt.AddDays(10),
            DueAtSnapshot = dueAt,
            LatePenaltyPerDaySnapshot = 15
        };

        Assert.Equal(40, GradingRules.CalculateLatePenalty(submission, 40));
    }

    [Fact]
    public void OnTimeSubmissionHasNoLatePenalty()
    {
        var dueAt = DateTimeOffset.Parse("2026-12-01T10:00:00Z");
        var submission = new Submission
        {
            SubmittedAt = dueAt,
            DueAtSnapshot = dueAt,
            LatePenaltyPerDaySnapshot = 5
        };

        Assert.Equal(0, GradingRules.CalculateLatePenalty(submission, 80));
    }
}
