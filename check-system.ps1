param(
    [int]$AssignmentId = 1,
    [int]$StudentId = 1
)

$ErrorActionPreference = "Stop"
$script:WebSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$script:CsrfHeaderName = ""
$script:CsrfToken = ""

function Invoke-JsonUtf8 {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Uri,
        [string]$Method = "GET",
        [object]$Body
    )

    $request = @{
        Uri = $Uri
        Method = $Method
        UseBasicParsing = $true
        WebSession = $script:WebSession
        ErrorAction = "Stop"
    }

    if ($PSBoundParameters.ContainsKey("Body")) {
        $request.ContentType = "application/json"
        $request.Body = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Compress))
    }
    if ($Method -notin @("GET", "HEAD", "OPTIONS")) {
        if ([string]::IsNullOrWhiteSpace($script:CsrfToken)) {
            throw "CSRF token is unavailable. Authenticate with /auth/csrf before sending a request."
        }
        $headers = @{}
        $headers[$script:CsrfHeaderName] = $script:CsrfToken
        $request.Headers = $headers
    }

    $response = Invoke-WebRequest @request
    $json = [Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray())
    if ([string]::IsNullOrWhiteSpace($json)) {
        return $null
    }

    return ($json | ConvertFrom-Json)
}

function Wait-ForHttp {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Uri,
        [int]$TimeoutSeconds = 45
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $lastError = "No response received."
    do {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri $Uri -ErrorAction Stop
            if ($response.StatusCode -eq 200) {
                return $response
            }
            $lastError = "HTTP status $($response.StatusCode)."
        } catch [System.Net.WebException] {
            $lastError = $_.Exception.Message
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)

    throw "Endpoint '$Uri' was not ready after $TimeoutSeconds seconds. Last error: $lastError"
}

$runningServices = @(docker compose ps --services --status running)
if ($LASTEXITCODE -ne 0) {
    throw "Could not read Docker Compose service status. Run this script from the project folder."
}

foreach ($service in @("api", "grading-worker", "notification", "postgres", "rabbitmq")) {
    if ($runningServices -notcontains $service) {
        throw "Required service '$service' is not running. Start the stack with: docker compose up --build --remove-orphans"
    }
}
Write-Host "PASS: API, worker, notification, PostgreSQL, and RabbitMQ containers are running."

$homepage = Wait-ForHttp "http://localhost:8080/"
if ($homepage.StatusCode -ne 200) {
    throw "Student homepage did not return HTTP 200."
}
Write-Host "PASS: Student homepage is available at http://localhost:8080."

$demoPassword = $env:DEMO_PASSWORD
if ([string]::IsNullOrWhiteSpace($demoPassword)) {
    $securePassword = Read-Host "Enter the demo password from the API startup log" -AsSecureString
    $passwordPointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
    try {
        $demoPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($passwordPointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($passwordPointer)
    }
}
if ([string]::IsNullOrWhiteSpace($demoPassword)) {
    throw "Set DEMO_PASSWORD or enter the one-time password printed by the API."
}

$csrf = Invoke-JsonUtf8 "http://localhost:8080/auth/csrf"
$script:CsrfHeaderName = $csrf.headerName
$script:CsrfToken = $csrf.token
$username = if ([string]::IsNullOrWhiteSpace($env:DEMO_USERNAME)) { "admin" } else { $env:DEMO_USERNAME }
$session = $null
$loginDeadline = (Get-Date).AddSeconds(45)
do {
    try {
        $session = Invoke-JsonUtf8 `
            -Uri "http://localhost:8080/auth/login" `
            -Method "POST" `
            -Body @{ username = $username; password = $demoPassword }
        break
    } catch {
        $statusCode = 0
        if ($_.Exception.Response -and $_.Exception.Response.StatusCode) {
            $statusCode = [int]$_.Exception.Response.StatusCode
        }
        if ($statusCode -ne 401 -or (Get-Date) -ge $loginDeadline) {
            throw
        }
        Start-Sleep -Seconds 2
    }
} while ((Get-Date) -lt $loginDeadline)
if ($null -eq $session) {
    throw "Could not log in as '$username' within 45 seconds. Confirm the demo password and wait for API startup."
}
if ($session.role -notin @("ADMIN", "TEACHER")) {
    throw "The system check requires an admin or teacher account; '$username' has role '$($session.role)'."
}
 $csrf = Invoke-JsonUtf8 "http://localhost:8080/auth/csrf"
$script:CsrfHeaderName = $csrf.headerName
$script:CsrfToken = $csrf.token
Write-Host "PASS: Logged in as $username with role $($session.role)."

$assignments = @(Invoke-JsonUtf8 "http://localhost:8080/assignments")
if ($assignments.Count -eq 0) {
    throw "No assignments were returned by GET /assignments."
}
$students = @(Invoke-JsonUtf8 "http://localhost:8080/students")
if ($students.Count -eq 0) {
    throw "No students were returned by GET /students."
}
$samplePrefix = -join @(
    [char]0x0042, [char]0x00E0, [char]0x0069, [char]0x0020,
    [char]0x006D, [char]0x1EAB, [char]0x0075, [char]0x0020,
    [char]0x0063, [char]0x1EE7, [char]0x0061, [char]0x0020
)
foreach ($student in $students) {
    $studentSubmissions = @(Invoke-JsonUtf8 "http://localhost:8080/students/$($student.id)/submissions")
    $sampleCount = @($studentSubmissions | Where-Object { $_.content.StartsWith($samplePrefix) }).Count
    if ($sampleCount -ne 2) {
        throw "Student $($student.id) should have two seeded sample submissions; found $sampleCount."
    }
    if ($student.submissionCount -ne $studentSubmissions.Count) {
        throw "Dashboard submission count does not match history for student $($student.id)."
    }
}
$assignment = $assignments | Where-Object { $_.id -eq $AssignmentId } | Select-Object -First 1
if ($null -eq $assignment) {
    throw "Assignment ID $AssignmentId was not found."
}
Write-Host "PASS: GET /assignments returned $($assignments.Count) assignment(s)."
Write-Host "PASS: GET /students returned $($students.Count) sample student(s), each with two sample submissions and accurate dashboard counts."

$submission = Invoke-JsonUtf8 `
    -Uri "http://localhost:8080/assignments/$AssignmentId/submissions" `
    -Method "POST" `
    -Body @{
        studentId = $StudentId
        content = "Explain algorithm with code and test result. Check run $([Guid]::NewGuid().ToString('N'))"
    }

if ($submission.status -ne "SUBMITTED") {
    throw "Expected a new submission to start as SUBMITTED, got '$($submission.status)'."
}
Write-Host "PASS: POST created submission #$($submission.id) with status SUBMITTED."

$deadline = (Get-Date).AddSeconds(15)
$observedGrading = $false
do {
    Start-Sleep -Milliseconds 150
    $result = Invoke-JsonUtf8 "http://localhost:8080/submissions/$($submission.id)"
    if ($result.status -eq "GRADING") {
        $observedGrading = $true
    }
} while ($result.status -ne "GRADED" -and (Get-Date) -lt $deadline)

if ($result.status -ne "GRADED") {
    throw "Submission #$($submission.id) did not reach GRADED within 15 seconds; last status: $($result.status)."
}
if ($null -eq $result.score -or $result.score -lt 0 -or $result.score -gt 100) {
    throw "Submission #$($submission.id) has an invalid score."
}
if ([string]::IsNullOrWhiteSpace($result.feedback) -or $null -eq $result.gradedAt) {
    throw "Submission #$($submission.id) is missing feedback or gradedAt."
}
Write-Host "PASS: GET /submissions/$($submission.id) returned GRADED, score $($result.score), feedback, and gradedAt."
Write-Host "INFO: Observed committed GRADING state: $observedGrading."

$history = @(Invoke-JsonUtf8 "http://localhost:8080/students/$StudentId/submissions")
if (-not ($history | Where-Object { $_.id -eq $submission.id })) {
    throw "Submission #$($submission.id) was not found in the student's submission history."
}
Write-Host "PASS: GET /students/$StudentId/submissions contains submission #$($submission.id)."

$null = Wait-ForHttp "http://localhost:8081/actuator/health"
$notificationHealth = Invoke-JsonUtf8 "http://localhost:8081/actuator/health"
if ($notificationHealth.status -ne "UP") {
    throw "Notification Service health is '$($notificationHealth.status)'."
}
Write-Host "PASS: Notification Service is healthy at http://localhost:8081."
Write-Host "REALTIME: Open http://localhost:8080, select student $StudentId, and confirm the notification status says connected."
