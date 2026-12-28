using GradingSystem;
using GradingSystem.Data;
using GradingSystem.Messaging;
using GradingSystem.Models;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authentication.Cookies;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Routing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Options;
using System.Security.Claims;
using System.Text.Encodings.Web;
using System.Text.Json;
using Xunit;

namespace GradingSystem.Tests;

public sealed class ApiRouteRegistrationTests
{
    [Fact]
    public async Task AuthenticatedReadRoutesReturnMappedDatabaseData()
    {
        var builder = WebApplication.CreateBuilder();
        builder.WebHost.UseUrls("http://127.0.0.1:0");
        builder.Services.AddAuthentication("Test")
            .AddScheme<AuthenticationSchemeOptions, TestAuthenticationHandler>("Test", _ => { });
        builder.Services.AddAuthorization(options =>
        {
            options.AddPolicy("TeacherOrAdmin", policy => policy.RequireRole("TEACHER", "ADMIN"));
            options.AddPolicy("AdminOnly", policy => policy.RequireRole("ADMIN"));
        });
        builder.Services.AddDbContext<GradingDbContext>(options => options.UseInMemoryDatabase("route-test"));
        builder.Services.AddSingleton<RabbitBus>();
        await using var app = builder.Build();
        await using (var scope = app.Services.CreateAsyncScope())
        {
            var db = scope.ServiceProvider.GetRequiredService<GradingDbContext>();
            var course = new Course { Code = "CT999", Name = "Kiểm thử API" };
            var academicClass = new AcademicClass
            {
                Course = course, ClassCode = "CT999-01", Name = "Lớp kiểm thử",
                Term = "Học kỳ 1", AcademicYear = "2026-2027"
            };
            db.Courses.Add(course);
            db.Classes.Add(academicClass);
            db.Assignments.Add(new Assignment
            {
                Title = "Bài kiểm thử", Description = "Kiểm tra phản hồi API", AcademicClass = academicClass
            });
            db.Students.Add(new Student { Name = "Sinh viên kiểm thử" });
            await db.SaveChangesAsync();
        }
        app.UseAuthentication();
        app.UseAuthorization();
        ApiEndpoints.MapAuthentication(app);
        ApiEndpoints.MapApiEndpoints(app);

        await app.StartAsync();
        try
        {
            var address = app.Services.GetRequiredService<Microsoft.AspNetCore.Hosting.Server.IServer>()
                .Features.Get<Microsoft.AspNetCore.Hosting.Server.Features.IServerAddressesFeature>()!
                .Addresses.Single();
            using var client = new HttpClient { BaseAddress = new Uri(address) };
            var assignmentsResponse = await client.GetAsync("/assignments");
            Assert.Equal(System.Net.HttpStatusCode.OK, assignmentsResponse.StatusCode);
            using var assignmentsJson = JsonDocument.Parse(await assignmentsResponse.Content.ReadAsStringAsync());
            Assert.Equal("Bài kiểm thử", assignmentsJson.RootElement[0].GetProperty("title").GetString());

            var classesResponse = await client.GetAsync("/classes");
            Assert.Equal(System.Net.HttpStatusCode.OK, classesResponse.StatusCode);
            using var classesJson = JsonDocument.Parse(await classesResponse.Content.ReadAsStringAsync());
            Assert.Equal("CT999", classesJson.RootElement[0].GetProperty("courseCode").GetString());

            var studentsResponse = await client.GetAsync("/students");
            Assert.Equal(System.Net.HttpStatusCode.OK, studentsResponse.StatusCode);
            using var studentsJson = JsonDocument.Parse(await studentsResponse.Content.ReadAsStringAsync());
            Assert.Equal("Sinh viên kiểm thử", studentsJson.RootElement[0].GetProperty("name").GetString());

            var patterns = app.Services.GetRequiredService<EndpointDataSource>().Endpoints
                .OfType<RouteEndpoint>().Select(endpoint => endpoint.RoutePattern.RawText).ToArray();
            Assert.Contains("/assignments", patterns);
            Assert.Contains("/reports/dashboard", patterns);
            Assert.Contains("/exam-templates/{templateId:long}/questions/{questionId:long}", patterns);
        }
        finally
        {
            await app.StopAsync();
        }
    }

    private sealed class TestAuthenticationHandler(
        IOptionsMonitor<AuthenticationSchemeOptions> options,
        ILoggerFactory logger,
        UrlEncoder encoder)
        : AuthenticationHandler<AuthenticationSchemeOptions>(options, logger, encoder)
    {
        protected override Task<AuthenticateResult> HandleAuthenticateAsync()
        {
            var claims = new[]
            {
                new Claim(ClaimTypes.NameIdentifier, "1"),
                new Claim(ClaimTypes.Name, "teacher"),
                new Claim(ClaimTypes.Role, "TEACHER")
            };
            var principal = new ClaimsPrincipal(new ClaimsIdentity(claims, Scheme.Name));
            var ticket = new AuthenticationTicket(principal, Scheme.Name);
            return Task.FromResult(AuthenticateResult.Success(ticket));
        }
    }
}
