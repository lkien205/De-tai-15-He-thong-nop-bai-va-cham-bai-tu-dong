using System.ComponentModel.DataAnnotations;

namespace GradingSystem;

public sealed class ValidationFilter : IEndpointFilter
{
    public async ValueTask<object?> InvokeAsync(EndpointFilterInvocationContext context, EndpointFilterDelegate next)
    {
        foreach (var argument in context.Arguments)
        {
            if (argument is null || argument.GetType().Namespace != typeof(CreateSubmissionRequest).Namespace) continue;
            var results = new List<ValidationResult>();
            if (!Validator.TryValidateObject(argument, new ValidationContext(argument), results, validateAllProperties: true))
            {
                var errors = results
                    .SelectMany(result => result.MemberNames.DefaultIfEmpty("request")
                        .Select(member => (member, error: result.ErrorMessage ?? "Invalid value.")))
                    .GroupBy(item => item.member)
                    .ToDictionary(group => group.Key, group => group.Select(item => item.error).ToArray());
                return Results.ValidationProblem(errors);
            }
        }
        return await next(context);
    }
}
