using System.Collections.Concurrent;
using System.Net.WebSockets;
using System.Text;
using System.Text.Json;
using GradingSystem.Data;
using GradingSystem.Models;
using GradingSystem.Services;
using Microsoft.EntityFrameworkCore;
using RabbitMQ.Client;
using RabbitMQ.Client.Events;
using RabbitMQ.Client.Exceptions;

namespace GradingSystem.Messaging;

public sealed class RabbitBus(IConfiguration configuration, ILogger<RabbitBus> logger) : IDisposable
{
    private readonly ConnectionFactory _factory = new()
    {
        HostName = configuration["RabbitMq:Host"] ?? "localhost",
        Port = int.TryParse(configuration["RabbitMq:Port"], out var port) ? port : 5672,
        UserName = configuration["RabbitMq:Username"] ?? "guest",
        Password = configuration["RabbitMq:Password"] ?? "guest",
        DispatchConsumersAsync = true,
        AutomaticRecoveryEnabled = true
    };
    private IConnection? _connection;
    private readonly object _connectionLock = new();

    public IConnection Connection
    {
        get
        {
            if (_connection is { IsOpen: true }) return _connection;
            lock (_connectionLock)
            {
                if (_connection is { IsOpen: true }) return _connection;
                _connection?.Dispose();
                _connection = _factory.CreateConnection();
                logger.LogInformation("Connected to RabbitMQ at {Host}:{Port}", _factory.HostName, _factory.Port);
                return _connection;
            }
        }
    }

    public async Task WaitForConnectionAsync(CancellationToken cancellationToken)
    {
        var delay = TimeSpan.FromSeconds(1);
        while (true)
        {
            cancellationToken.ThrowIfCancellationRequested();
            try
            {
                _ = Connection;
                return;
            }
            catch (BrokerUnreachableException exception)
            {
                logger.LogWarning(exception, "RabbitMQ is unavailable; retrying in {DelaySeconds} seconds.",
                    delay.TotalSeconds);
                await Task.Delay(delay, cancellationToken);
                delay = TimeSpan.FromSeconds(Math.Min(delay.TotalSeconds * 2, 10));
            }
        }
    }

    public Task PublishAsync<T>(string queue, T message, CancellationToken cancellationToken = default)
    {
        cancellationToken.ThrowIfCancellationRequested();
        using var channel = Connection.CreateModel();
        channel.QueueDeclare(queue, durable: true, exclusive: false, autoDelete: false);
        var properties = channel.CreateBasicProperties();
        properties.Persistent = true;
        properties.ContentType = "application/json";
        var body = JsonSerializer.SerializeToUtf8Bytes(message, JsonDefaults.Options);
        channel.BasicPublish("", queue, properties, body);
        return Task.CompletedTask;
    }

    public void Dispose()
    {
        _connection?.Dispose();
        _connection = null;
    }
}

public static class JsonDefaults
{
    public static readonly JsonSerializerOptions Options = new(JsonSerializerDefaults.Web)
    {
        Converters = { new System.Text.Json.Serialization.JsonStringEnumConverter() }
    };
}

public sealed class GradingWorkerService(
    RabbitBus bus,
    IServiceScopeFactory scopeFactory,
    ILogger<GradingWorkerService> logger) : BackgroundService
{
    public const string GradingQueue = "grading.requests";
    public const string ResultQueue = "grading.results";

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        await bus.WaitForConnectionAsync(stoppingToken);
        using var channel = bus.Connection.CreateModel();
        channel.QueueDeclare(GradingQueue, durable: true, exclusive: false, autoDelete: false);
        channel.QueueDeclare(ResultQueue, durable: true, exclusive: false, autoDelete: false);
        channel.BasicQos(0, 1, false);
        var consumer = new AsyncEventingBasicConsumer(channel);
        consumer.Received += async (_, delivery) =>
        {
            try
            {
                var request = JsonSerializer.Deserialize<GradingRequest>(delivery.Body.Span, JsonDefaults.Options)
                    ?? throw new InvalidDataException("Invalid grading request.");
                var result = await GradeAsync(request.SubmissionId, stoppingToken);
                await bus.PublishAsync(ResultQueue, result, stoppingToken);
                channel.BasicAck(delivery.DeliveryTag, multiple: false);
            }
            catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
            {
                channel.BasicNack(delivery.DeliveryTag, multiple: false, requeue: true);
                throw;
            }
            catch (Exception exception)
            {
                logger.LogError(exception, "Grading request failed.");
                channel.BasicAck(delivery.DeliveryTag, multiple: false);
            }
        };
        channel.BasicConsume(GradingQueue, autoAck: false, consumer);
        logger.LogInformation("Grading worker is consuming {Queue}", GradingQueue);
        await Task.Delay(Timeout.Infinite, stoppingToken);
    }

    private async Task<GradingResult> GradeAsync(long submissionId, CancellationToken cancellationToken)
    {
        using var scope = scopeFactory.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<GradingDbContext>();
        var submission = await db.Submissions
            .Include(x => x.Assignment)
            .Include(x => x.Student)
            .SingleOrDefaultAsync(x => x.Id == submissionId, cancellationToken)
            ?? throw new InvalidOperationException($"Submission not found: {submissionId}");
        if (submission.Status == SubmissionStatus.GRADED)
        {
            return ToResult(submission);
        }

        submission.Status = SubmissionStatus.GRADING;
        AuditWriter.Record(db, null, "GRADING_STARTED", "Submission", submissionId,
            new { assignmentId = submission.AssignmentId, studentId = submission.StudentId }, system: true);
        await db.SaveChangesAsync(cancellationToken);
        await Task.Delay(TimeSpan.FromMilliseconds(1500), cancellationToken);

        var rawScore = GradingRules.SimulateScore(submission.Content);
        var latePenalty = GradingRules.CalculateLatePenalty(submission, rawScore);
        var feedback = rawScore >= 80
            ? "Bài làm tốt. Nội dung có cấu trúc rõ ràng."
            : rawScore >= 50
                ? "Đạt yêu cầu cơ bản. Cần bổ sung giải thích và ví dụ."
                : "Cần hoàn thiện nội dung và nộp lại.";
        if (latePenalty > 0) feedback += $" Trừ {latePenalty} điểm do nộp trễ.";
        submission.SetResult(rawScore, latePenalty, feedback);
        AuditWriter.Record(db, null, "GRADING_COMPLETED", "Submission", submissionId,
            new { score = submission.Score, rawScore, latePenalty, status = submission.Status.ToString() }, system: true);
        await db.SaveChangesAsync(cancellationToken);
        return ToResult(submission);
    }

    private static GradingResult ToResult(Submission submission) =>
        new(submission.Id, submission.StudentId, submission.AssignmentId, submission.Status, submission.Score,
            submission.RawScore, submission.LatePenalty, submission.IsLate, submission.Feedback, submission.GradedAt);

}

public sealed class StompHub(ILogger<StompHub> logger)
{
    private sealed record Client(
        WebSocket Socket,
        ConcurrentDictionary<string, string> Subscriptions,
        SemaphoreSlim SendLock);
    private readonly ConcurrentDictionary<Guid, Client> _clients = new();

    public async Task HandleAsync(HttpContext context)
    {
        if (!context.WebSockets.IsWebSocketRequest)
        {
            context.Response.StatusCode = StatusCodes.Status400BadRequest;
            return;
        }

        using var socket = await context.WebSockets.AcceptWebSocketAsync();
        var id = Guid.NewGuid();
        var client = new Client(socket, new ConcurrentDictionary<string, string>(), new SemaphoreSlim(1, 1));
        _clients[id] = client;
        var buffer = new byte[4096];
        var frame = new StringBuilder();
        try
        {
            while (socket.State == WebSocketState.Open && !context.RequestAborted.IsCancellationRequested)
            {
                var result = await socket.ReceiveAsync(buffer, context.RequestAborted);
                if (result.MessageType == WebSocketMessageType.Close) break;
                if (result.MessageType != WebSocketMessageType.Text) continue;
                frame.Append(Encoding.UTF8.GetString(buffer, 0, result.Count));
                if (frame.Length > 16384)
                {
                    await SendFrameAsync(client, "ERROR\nmessage:Frame too large\n\n\0", context.RequestAborted);
                    break;
                }
                var text = frame.ToString();
                var end = text.IndexOf('\0');
                while (end >= 0)
                {
                    await HandleFrameAsync(client, text[..end], context.RequestAborted);
                    text = text[(end + 1)..];
                    end = text.IndexOf('\0');
                }
                frame.Clear();
                frame.Append(text);
            }
        }
        catch (OperationCanceledException) when (context.RequestAborted.IsCancellationRequested) { }
        catch (WebSocketException exception)
        {
            logger.LogDebug(exception, "Notification WebSocket closed.");
        }
        finally
        {
            _clients.TryRemove(id, out _);
            if (socket.State == WebSocketState.Open)
                await socket.CloseAsync(WebSocketCloseStatus.NormalClosure, "closed", CancellationToken.None);
            client.SendLock.Dispose();
        }
    }

    public async Task BroadcastAsync(GradingResult result, CancellationToken cancellationToken)
    {
        var destination = $"/topic/students/{result.StudentId}";
        var body = JsonSerializer.Serialize(result, JsonDefaults.Options);
        var utf8Length = Encoding.UTF8.GetByteCount(body);
        var sends = new List<Task>();
        foreach (var client in _clients.Values)
        {
            var subscription = client.Subscriptions.FirstOrDefault(x => x.Value == destination);
            if (subscription.Key is null || client.Socket.State != WebSocketState.Open) continue;
            var frame = $"MESSAGE\nsubscription:{subscription.Key}\ndestination:{destination}\ncontent-type:application/json\ncontent-length:{utf8Length}\n\n{body}\0";
            sends.Add(SendFrameAsync(client, frame, cancellationToken));
        }
        await Task.WhenAll(sends);
    }

    private static async Task HandleFrameAsync(Client client, string raw, CancellationToken cancellationToken)
    {
        var separator = raw.IndexOf("\n\n", StringComparison.Ordinal);
        var headerText = separator >= 0 ? raw[..separator] : raw;
        var body = separator >= 0 ? raw[(separator + 2)..] : "";
        var lines = headerText.Split('\n');
        if (lines.Length == 0) return;
        var command = lines[0].TrimEnd('\r');
        var headers = lines.Skip(1).Select(line => line.TrimEnd('\r'))
            .Select(line => line.Split(':', 2))
            .Where(pair => pair.Length == 2)
            .ToDictionary(pair => pair[0], pair => pair[1], StringComparer.OrdinalIgnoreCase);
        if (command == "CONNECT" || command == "STOMP")
        {
            await SendFrameAsync(client, "CONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0", cancellationToken);
        }
        else if (command == "SUBSCRIBE"
                 && headers.TryGetValue("id", out var subscriptionId)
                 && headers.TryGetValue("destination", out var destination))
        {
            client.Subscriptions[subscriptionId] = destination;
        }
        else if (command == "DISCONNECT")
        {
            await client.Socket.CloseAsync(WebSocketCloseStatus.NormalClosure, "disconnected", cancellationToken);
        }
        else if (command == "SEND" || command == "UNSUBSCRIBE" || command == "ACK" || command == "NACK")
        {
            return;
        }
        else
        {
            var safeBody = body.Replace("\0", "", StringComparison.Ordinal);
            await SendFrameAsync(client, $"ERROR\nmessage:Unsupported command\n\n{safeBody}\0", cancellationToken);
        }
    }

    private static async Task SendFrameAsync(Client client, string frame, CancellationToken cancellationToken)
    {
        var bytes = Encoding.UTF8.GetBytes(frame);
        await client.SendLock.WaitAsync(cancellationToken);
        try
        {
            if (client.Socket.State == WebSocketState.Open)
                await client.Socket.SendAsync(bytes, WebSocketMessageType.Text, true, cancellationToken);
        }
        finally
        {
            client.SendLock.Release();
        }
    }
}

public sealed class NotificationConsumer(RabbitBus bus, StompHub hub, ILogger<NotificationConsumer> logger)
    : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        await bus.WaitForConnectionAsync(stoppingToken);
        using var channel = bus.Connection.CreateModel();
        channel.QueueDeclare(GradingWorkerService.ResultQueue, durable: true, exclusive: false, autoDelete: false);
        channel.BasicQos(0, 1, false);
        var consumer = new AsyncEventingBasicConsumer(channel);
        consumer.Received += async (_, delivery) =>
        {
            try
            {
                var result = JsonSerializer.Deserialize<GradingResult>(delivery.Body.Span, JsonDefaults.Options)
                    ?? throw new InvalidDataException("Invalid grading result.");
                await hub.BroadcastAsync(result, stoppingToken);
                channel.BasicAck(delivery.DeliveryTag, multiple: false);
            }
            catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
            {
                channel.BasicNack(delivery.DeliveryTag, multiple: false, requeue: true);
                throw;
            }
            catch (Exception exception)
            {
                logger.LogError(exception, "Could not deliver grading notification.");
                channel.BasicNack(delivery.DeliveryTag, multiple: false, requeue: true);
            }
        };
        channel.BasicConsume(GradingWorkerService.ResultQueue, autoAck: false, consumer);
        logger.LogInformation("Notification service is consuming {Queue}", GradingWorkerService.ResultQueue);
        await Task.Delay(Timeout.Infinite, stoppingToken);
    }
}
