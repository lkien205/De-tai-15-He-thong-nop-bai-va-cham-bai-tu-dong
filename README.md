# Hệ thống nộp bài và chấm bài tự động
- Sinh viên thực hiện: Lục Văn Kiên
- Lớp: CNTT K23A
- Mã sinh viên: DTC245200474
- Giảng viên hướng dẫn: Nguyễn Toàn Thắng
- Đề tài: Đề 15 Hệ thống nộp bài và chấm bài tự động

Hệ thống minh họa luồng:

```text
Student Client -> API -> RabbitMQ -> Grading Worker -> RabbitMQ
                                                  -> Notification Service -> WebSocket -> Client
                 |                 |                      |
                 +-----------------+----------------------+
                                   PostgreSQL
```

## Công nghệ

- C# 14, ASP.NET Core 10
- Entity Framework Core 10, Npgsql
- PostgreSQL
- RabbitMQ
- Docker Compose
- WebSocket/STOMP cho thông báo realtime

## Khởi chạy

```powershell
cd C:\Users\ADMIN\Downloads\grading-system
$env:DEMO_PASSWORD = "Thay-bang-mat-khau-demo-rieng"
docker compose up --build --remove-orphans
```

Nếu `DEMO_PASSWORD` được đặt, các tài khoản demo dùng mật khẩu này (và được đồng bộ lại khi khởi động API). Nếu bỏ trống, API tạo mật khẩu ngẫu nhiên một lần và ghi vào log lúc tạo tài khoản; lấy lại bằng `docker compose logs api`. Không dùng mật khẩu demo trên môi trường công khai.

Compose chạy riêng các service:

- API và giao diện sinh viên: http://localhost:8080
- Notification Service (WebSocket): ws://localhost:8081/ws
- RabbitMQ Management: http://localhost:15672 (guest / guest)
- PostgreSQL: localhost:5432

API, Grading Worker và Notification Service là ba container C# độc lập, dùng chung image ASP.NET Core 10 và kết nối tới PostgreSQL/RabbitMQ. Khi tắt, dùng `Ctrl+C`; dữ liệu database được giữ trong volume `postgres_data`. Có thể chạy nền bằng `docker compose up --build --remove-orphans -d`.

## API

```text
GET  /auth/csrf
POST /auth/login
GET  /auth/me
POST /auth/change-password
POST /auth/logout
GET  /assignments?search={title-or-description}&classId={id}
GET  /assignments/upcoming?days={1..30}
GET  /students
POST /assignments/{id}/submissions
GET  /submissions/{id}
PUT  /submissions/{id}/grade
GET  /students/{studentId}/submissions
GET  /students/{studentId}/submissions/page?page={0-based}&size={1..100}

GET  /courses
POST /courses
GET  /classes?courseId={id}
POST /classes
GET  /teachers
POST /teachers
GET  /classes/{classId}/students
POST /classes/{classId}/students/{studentId}
DELETE /classes/{classId}/students/{studentId}
GET  /classes/{classId}/teachers
POST /classes/{classId}/teachers/{teacherId}
DELETE /classes/{classId}/teachers/{teacherId}
GET  /teachers/{teacherId}/classes
GET  /classes/{classId}/assignments
POST /classes/{classId}/assignments
GET  /classes/{classId}/schedule
POST /classes/{classId}/schedule
PUT  /classes/{classId}/schedule/{eventId}
DELETE /classes/{classId}/schedule/{eventId}
PUT  /assignments/{assignmentId}/deadline
GET  /audit-events?limit={1..500}&actor={username}&action={action}
GET  /reports/dashboard?classId={id}
GET  /reports/score-distribution?classId={id}
GET  /reports/student-rankings?classId={id}
GET  /reports/submission-similarity?assignmentId={id}
GET  /reports/submissions.csv?classId={id}
GET  /question-bank?search={prompt}&type={MULTIPLE_CHOICE|SHORT_ANSWER}
POST /question-bank
DELETE /question-bank/{questionId}
GET  /exam-templates
POST /exam-templates
DELETE /exam-templates/{templateId}
GET  /exam-templates/{templateId}
POST /exam-templates/{templateId}/questions
DELETE /exam-templates/{templateId}/questions/{questionId}
```

Các API ghi dữ liệu yêu cầu session đăng nhập và header CSRF. Ví dụ đăng nhập và gửi bài từ PowerShell:

```powershell
$webSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$csrf = Invoke-RestMethod "http://localhost:8080/auth/csrf" -WebSession $webSession
$headers = @{}
$headers[$csrf.headerName] = $csrf.token
$login = @{
  username = "admin"
  password = $env:DEMO_PASSWORD
} | ConvertTo-Json
Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8080/auth/login" `
  -WebSession $webSession -Headers $headers `
  -ContentType "application/json" -Body $login

$body = @{ studentId = 1; content = "Giải thích thuật toán sắp xếp, ví dụ code và test kết quả" } | ConvertTo-Json
Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8080/assignments/1/submissions" `
  -WebSession $webSession -Headers $headers `
  -ContentType "application/json" -Body $body
```

Submission được lưu với trạng thái `SUBMITTED`; API chỉ gửi thông điệp chấm sau khi transaction lưu bài nộp commit. Worker commit trạng thái `GRADING`, giả lập chấm, lưu điểm/nhận xét với trạng thái `GRADED`, rồi phát sự kiện kết quả vào RabbitMQ. Notification Service nhận sự kiện và gửi tới topic STOMP `/topic/students/{studentId}`.

Giao diện tại `http://localhost:8080` yêu cầu đăng nhập và tự subscribe topic theo sinh viên đang chọn để cập nhật điểm realtime. Tài khoản gồm `admin`, `giangvien` và `hocsinh01` đến `hocsinh08`; vai trò sinh viên chỉ xem/nộp bài cho hồ sơ được liên kết. Dữ liệu gốc gồm bảy bài tập, tám sinh viên và hai bài nộp mẫu đã chấm cho mỗi sinh viên.

## Lớp học và lịch học

Tab `Lớp học` cho phép tạo môn học, lớp, giảng viên, đăng ký sinh viên, phân công giảng viên và gắn bài tập vào lớp. Có năm môn/lớp/giảng viên mẫu; mỗi lớp có roster sinh viên và dữ liệu được nạp idempotent.

Tab `Lịch học` cho phép tạo, sửa và gỡ lịch học/lịch kiểm tra, đặt hạn nộp cho bài tập và cấu hình có chấp nhận bài trễ hay không. Nếu cho phép nộp trễ, mỗi khoảng 24 giờ bắt đầu sau hạn sẽ trừ số điểm đã cấu hình; điểm cuối không thấp hơn 0. Bài nộp lưu ảnh chụp hạn và chính sách tại thời điểm nộp để việc sửa hạn sau này không thay đổi kết quả lịch sử.

Thời gian API được truyền theo ISO-8601; giao diện chuyển thời gian nhập từ múi giờ trình duyệt sang UTC. Lịch có chín sự kiện mẫu và các bài tập mẫu có deadline/chính sách trễ.

Tab `Nhật ký` và API `GET /audit-events` hiển thị tối đa 500 thao tác gần nhất, gồm thay đổi môn/lớp/giảng viên/danh sách lớp/bài tập, lịch/hạn nộp, nội dung đề, tài khoản mẫu và tiến trình chấm. Các bản ghi được lưu cùng transaction nghiệp vụ; thao tác worker/khởi tạo dữ liệu được ghi nhận với tác nhân `system`.

Tab `Báo cáo` cung cấp số lượng bài nộp theo trạng thái, bài trễ và điểm trung bình; có thể lọc số liệu theo lớp. API CSV xuất danh sách bài nộp, trạng thái, thời gian, điểm và nhận xét; các ô có tiền tố công thức bảng tính được xử lý để tránh thực thi công thức khi mở tệp.

Tab `Ngân hàng câu hỏi` quản lý câu hỏi trắc nghiệm/tự luận ngắn và bộ đề tái sử dụng, cho phép thêm/gỡ câu hỏi và thiết lập điểm riêng trong từng bộ đề. Có tám câu hỏi mẫu và năm bộ đề mẫu. Đây là phần quản lý nội dung đề, chưa bao gồm phát hành kỳ thi, bài làm của sinh viên hay chấm đáp án. API quản lý, báo cáo, nhật ký và nội dung đáp án chỉ dành cho Teacher/Admin; không mở các cổng ứng dụng demo công khai. Notification Service WebSocket hiện vẫn chưa xác thực riêng.

## Chạy kiểm thử

Khi PostgreSQL và RabbitMQ đang chạy (ví dụ bằng Compose), chạy:

```powershell
dotnet test tests\GradingSystem.Tests\GradingSystem.Tests.csproj
```

Lệnh trên restore dependency, biên dịch backend C# và chạy các kiểm thử quy tắc chấm cùng đăng ký API. Chạy kiểm tra tích hợp trên các container bằng `.\check-system.ps1`.

## Kiểm tra nhanh toàn hệ thống

Sau khi chạy Compose, tại thư mục dự án dùng:

```powershell
.\check-system.ps1
```

Script kiểm tra container, giao diện, API, trạng thái chấm, lịch sử và sức khỏe Notification Service. Mỗi lần chạy sẽ tạo một bài nộp mẫu mới. Để xác nhận thông báo được đẩy realtime tới trình duyệt, mở giao diện, chọn sinh viên tương ứng và nộp bài từ form.
