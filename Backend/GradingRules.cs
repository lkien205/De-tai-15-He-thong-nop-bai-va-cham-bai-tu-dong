using GradingSystem.Models;

namespace GradingSystem.Services;

public static class GradingRules
{
    public static int SimulateScore(string content)
    {
        var score = 30 + Math.Min(content.Length / 10, 40);
        foreach (var keyword in new[] { "thuật toán", "giải thích", "ví dụ", "kết quả", "code", "test" })
            if (content.Contains(keyword, StringComparison.OrdinalIgnoreCase)) score += 10;
        return Math.Min(100, score);
    }

    public static int CalculateLatePenalty(Submission submission, int rawScore)
    {
        if (submission.DueAtSnapshot is not { } dueAt
            || submission.SubmittedAt <= dueAt
            || submission.LatePenaltyPerDaySnapshot <= 0) return 0;
        var lateDays = (long)Math.Ceiling((submission.SubmittedAt - dueAt).TotalDays);
        var daysToZero = (rawScore + (long)submission.LatePenaltyPerDaySnapshot - 1)
                         / submission.LatePenaltyPerDaySnapshot;
        return lateDays >= daysToZero ? rawScore : (int)(lateDays * submission.LatePenaltyPerDaySnapshot);
    }
}
