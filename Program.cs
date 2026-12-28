using System.Text.Json.Serialization;
using GradingSystem;
using GradingSystem.Data;
using GradingSystem.Messaging;
using Microsoft.AspNetCore.Authentication.Cookies;
using Microsoft.AspNetCore.Antiforgery;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.FileProviders;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Server.Kestrel.Core;

var mode = args.FirstOrDefault()?.ToLowerInvariant()
           ?? Environment.GetEnvironmentVariable("APP_MODE")?.ToLowerInvariant()
           ?? "api";
var connectionString = Environment.GetEnvironmentVariable("ConnectionStrings__Default")
    ?? Environment.GetEnvironmentVariable("DATABASE_URL")
    ?? "Host=localhost;Port=5432;Database=grading_db;Username=grading;Password=grading";

if (mode == "worker")
{
    var host = Host.CreateApplicationBuilder(args.Skip(1).ToArray());
    ConfigureSharedServices(host.Services, host.Configuration, connectionString);
    host.Services.AddHostedService<GradingWorkerService>();
    await host.Build().RunAsync();
    return;
}

var builder = WebApplication.CreateBuilder(args);
builder.Services.ConfigureHttpJsonOptions(options =>
{
    options.SerializerOptions.PropertyNamingPolicy = System.Text.Json.JsonNamingPolicy.CamelCase;
    options.SerializerOptions.Converters.Add(new JsonStringEnumConverter());
});
ConfigureSharedServices(builder.Services, builder.Configuration, connectionString);
builder.Services.AddAntiforgery(options =>
{
    options.HeaderName = "X-XSRF-TOKEN";
    options.Cookie.Name = "XSRF-TOKEN";
    options.Cookie.HttpOnly = false;
    options.Cookie.Path = "/";
    options.Cookie.SameSite = SameSiteMode.Lax;
});

if (mode == "notification")
{
    builder.WebHost.UseUrls($"http://0.0.0.0:{Environment.GetEnvironmentVariable("PORT") ?? "8081"}");
    builder.Services.AddSingleton<StompHub>();
    builder.Services.AddHostedService<NotificationConsumer>();
    var notificationApp = builder.Build();
    notificationApp.UseWebSockets();
    notificationApp.Map("/ws", (HttpContext context, StompHub hub) => hub.HandleAsync(context));
    notificationApp.MapGet("/actuator/health", () => Results.Ok(new { status = "UP" }));
    await notificationApp.RunAsync();
    return;
}

builder.WebHost.UseUrls($"http://0.0.0.0:{Environment.GetEnvironmentVariable("PORT") ?? "8080"}");
builder.Services.AddAuthentication(CookieAuthenticationDefaults.AuthenticationScheme)
    .AddCookie(options =>
    {
        options.Cookie.Name = "grading.session";
        options.Cookie.HttpOnly = true;
        options.Cookie.SameSite = SameSiteMode.Lax;
        options.SlidingExpiration = true;
        options.ExpireTimeSpan = TimeSpan.FromHours(8);
        options.Events.OnRedirectToLogin = context =>
        {
            context.Response.StatusCode = StatusCodes.Status401Unauthorized;
            return Task.CompletedTask;
        };
        options.Events.OnRedirectToAccessDenied = context =>
        {
            context.Response.StatusCode = StatusCodes.Status403Forbidden;
            return Task.CompletedTask;
        };
    });
builder.Services.AddAuthorization(options =>
{
    options.AddPolicy("TeacherOrAdmin", policy => policy.RequireRole("TEACHER", "ADMIN"));
    options.AddPolicy("AdminOnly", policy => policy.RequireRole("ADMIN"));
});

var app = builder.Build();
app.UseExceptionHandler(errorApp => errorApp.Run(async context =>
{
    var exception = context.Features.Get<Microsoft.AspNetCore.Diagnostics.IExceptionHandlerFeature>()?.Error;
    app.Logger.LogError(exception, "Unhandled application error.");
    context.Response.StatusCode = StatusCodes.Status500InternalServerError;
    context.Response.ContentType = "application/json";
    await context.Response.WriteAsJsonAsync(new { error = "An unexpected server error occurred." });
}));

var staticRoot = Path.Combine(app.Environment.ContentRootPath, "wwwroot");
if (!Directory.Exists(staticRoot))
    throw new DirectoryNotFoundException($"Static web root was not found: {staticRoot}");
app.UseDefaultFiles(new DefaultFilesOptions
{
    FileProvider = new PhysicalFileProvider(staticRoot)
});
app.UseStaticFiles(new StaticFileOptions
{
    FileProvider = new PhysicalFileProvider(staticRoot)
});
app.UseAuthentication();
app.UseAuthorization();
app.Use(async (context, next) =>
{
    var method = context.Request.Method;
    if (method is not ("GET" or "HEAD" or "OPTIONS" or "TRACE"))
    {
        try
        {
            await context.RequestServices.GetRequiredService<IAntiforgery>().ValidateRequestAsync(context);
        }
        catch (AntiforgeryValidationException)
        {
            context.Response.StatusCode = StatusCodes.Status400BadRequest;
            await context.Response.WriteAsJsonAsync(new { error = "Invalid or missing CSRF token." });
            return;
        }
    }
    await next();
});

await using (var scope = app.Services.CreateAsyncScope())
{
    var db = scope.ServiceProvider.GetRequiredService<GradingDbContext>();
    await DataSeeder.InitializeAsync(db, app.Configuration, app.Logger, CancellationToken.None);
}

app.MapGet("/auth/csrf", (HttpContext context, IAntiforgery antiforgery) =>
{
    var tokens = antiforgery.GetAndStoreTokens(context);
    return Results.Ok(new CsrfResponse("X-XSRF-TOKEN", tokens.RequestToken!));
});
ApiEndpoints.MapAuthentication(app);
app.MapGet("/actuator/health", () => Results.Ok(new { status = "UP" }));
app.MapGet("/actuator/info", () => Results.Ok(new { name = "grading-system", runtime = ".NET 8" }))
    .RequireAuthorization("AdminOnly");
ApiEndpoints.MapApiEndpoints(app);

await app.RunAsync();

static void ConfigureSharedServices(IServiceCollection services, IConfiguration configuration, string connectionString)
{
    services.AddDbContext<GradingDbContext>(options =>
        options.UseNpgsql(connectionString).UseSnakeCaseNamingConvention());
    services.AddSingleton<RabbitBus>();
}
