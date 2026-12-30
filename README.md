# Đề 15: Hệ thống nộp bài và chấm bài tự động

* **Sinh viên thực hiện:** Lục Văn Kiên
* **Mã sinh viên:** DTC245200474
* **Lớp:** CNTT K23A
* **Giảng viên hướng dẫn:** Nguyễn Toàn Thắng

---

## 1. Tổng quan và kiến trúc hệ thống

Hệ thống được thiết kế theo kiến trúc phân tán bất đồng bộ, tách biệt giữa cổng giao tiếp/API, tác vụ chấm bài nền và dịch vụ thông báo thời gian thực. Toàn bộ thông tin gốc về công nghệ, luồng dữ liệu, endpoint API và dữ liệu mẫu của dự án được giữ nguyên và chuẩn hóa lại theo cấu trúc báo cáo kỹ thuật.

### 1.1. Sơ đồ luồng xử lý

```text
Student Client -> API -> RabbitMQ -> Grading Worker -> RabbitMQ
                                                  -> Notification Service -> WebSocket -> Client
                 |                 |                      |
                 +-----------------+----------------------+
                                   PostgreSQL

```

### 1.2. Cơ chế xử lý bất đồng bộ và nhất quán dữ liệu

1. **Tiếp nhận và lưu bài nộp:** Bài nộp được ghi nhận với trạng thái `SUBMITTED`. API chỉ phát thông điệp yêu cầu chấm tới RabbitMQ sau khi transaction lưu bài nộp đã commit thành công.
2. **Chấm bài tự động:** Grading Worker tiêu thụ thông điệp, cập nhật trạng thái `GRADING` (commit DB), thực hiện giả lập chấm bài, lưu điểm và nhận xét với trạng thái `GRADED`, sau đó phát sự kiện kết quả vào RabbitMQ.
3. **Thông báo thời gian thực:** Notification Service nhận sự kiện từ RabbitMQ và đẩy tới topic STOMP `/topic/students/{studentId}`. Giao diện web tại `http://localhost:8080` yêu cầu đăng nhập và tự động subscribe theo sinh viên đang chọn để cập nhật điểm realtime.
4. **Nhật ký kiểm toán (Audit Log):** Các thay đổi nghiệp vụ được ghi nhận cùng transaction; thao tác của worker hoặc quá trình khởi tạo dữ liệu lưu với tác nhân `system`.

---

## 2. Công nghệ sử dụng

* **Ngôn ngữ & Framework:** C# 14, ASP.NET Core 10
* **ORM & Database Driver:** Entity Framework Core 10, Npgsql
* **Cơ sở dữ liệu:** PostgreSQL
* **Message Broker:** RabbitMQ
* **Triển khai & Điều phối:** Docker Compose
* **Giao tiếp thời gian thực:** WebSocket / STOMP

---

## 3. Hướng dẫn triển khai và khởi chạy

### 3.1. Khởi chạy bằng Docker Compose

```powershell
cd C:\Users\ADMIN\Downloads\grading-system
$env:DEMO_PASSWORD = "Thay-bang-mat-khau-demo-rieng"
docker compose up --build --remove-orphans

```

* **Quản lý mật khẩu demo:** Nếu `DEMO_PASSWORD` được thiết lập, các tài khoản demo sử dụng giá trị này và được đồng bộ lại khi API khởi động. Nếu bỏ trống, API sinh mật khẩu ngẫu nhiên một lần và ghi vào log lúc tạo tài khoản (xem lại bằng `docker compose logs api`). Không sử dụng mật khẩu demo trên môi trường công khai.
* **Chạy nền:** `docker compose up --build --remove-orphans -d`.
* **Dừng hệ thống:** Nhấn `Ctrl+C` (nếu chạy foreground). Dữ liệu PostgreSQL được bảo toàn trong volume `postgres_data`.

### 3.2. Danh sách dịch vụ và cổng kết nối

| Thành phần | Địa chỉ / Cổng | Ghi chú |
| --- | --- | --- |
| API & Giao diện sinh viên | `http://localhost:8080` | Container C# (ASP.NET Core 10) |
| Notification Service (WebSocket) | `ws://localhost:8081/ws` | Container C# (STOMP over WebSocket) |
| RabbitMQ Management | `http://localhost:15672` | Tài khoản mặc định: `guest` / `guest` |
| PostgreSQL | `localhost:5432` | Lưu trữ dữ liệu nghiệp vụ & audit |

> **Lưu ý kiến trúc:** API, Grading Worker và Notification Service là ba container C# độc lập, dùng chung image ASP.NET Core 10 và kết nối tới PostgreSQL/RabbitMQ.

---

## 4. Đặc tả API và xác thực

Các endpoint ghi dữ liệu yêu cầu phiên đăng nhập hợp lệ và header CSRF.

### 4.1. Ví dụ xác thực và nộp bài (PowerShell)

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

### 4.2. Danh sách endpoint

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

---

## 5. Chức năng nghiệp vụ và quy tắc vận hành

### 5.1. Quản lý lớp học và lịch học

* **Tab `Lớp học`:** Hỗ trợ tạo môn học, lớp, giảng viên; đăng ký sinh viên, phân công giảng viên và gắn bài tập vào lớp. Dữ liệu khởi tạo idempotent gồm 5 môn/lớp/giảng viên mẫu với roster sinh viên từng lớp.
* **Tab `Lịch học`:** Tạo, sửa, gỡ lịch học/lịch kiểm tra; cấu hình hạn nộp và chính sách nộp trễ. Khi cho phép nộp trễ, mỗi khoảng 24 giờ sau hạn sẽ trừ điểm theo cấu hình (điểm cuối không thấp hơn `0`). Hệ thống lưu ảnh chụp (snapshot) hạn nộp và chính sách tại thời điểm nộp để đảm bảo tính bất biến lịch sử.
* **Chuẩn thời gian:** API sử dụng ISO-8601; giao diện chuyển đổi từ múi giờ trình duyệt sang UTC. Dữ liệu mẫu gồm 9 sự kiện lịch và các bài tập có deadline/chính sách trễ.

### 5.2. Nhật ký kiểm toán (`Nhật ký`)

* Truy vấn qua giao diện hoặc `GET /audit-events` (tối đa 500 bản ghi gần nhất).
* Ghi nhận thay đổi về môn/lớp/giảng viên/danh sách lớp/bài tập, lịch/hạn nộp, nội dung đề, tài khoản mẫu và tiến trình chấm.

### 5.3. Báo cáo và xuất dữ liệu (`Báo cáo`)

* Thống kê số lượng bài nộp theo trạng thái, bài trễ và điểm trung bình (hỗ trợ lọc theo lớp).
* Xuất CSV (`GET /reports/submissions.csv`) gồm danh sách bài nộp, trạng thái, thời gian, điểm và nhận xét; có xử lý escape các ô có tiền tố công thức bảng tính để phòng tránh CSV/formula injection.

### 5.4. Ngân hàng câu hỏi (`Ngân hàng câu hỏi`)

* Quản lý câu hỏi trắc nghiệm (`MULTIPLE_CHOICE`), tự luận ngắn (`SHORT_ANSWER`) và bộ đề tái sử dụng (thiết lập điểm riêng cho từng câu hỏi trong bộ đề).
* Dữ liệu mẫu: 8 câu hỏi và 5 bộ đề. Phạm vi hiện tại dừng ở quản lý nội dung đề (chưa bao gồm phát hành kỳ thi, bài làm của sinh viên hay chấm đáp án).

### 5.5. Phân quyền và dữ liệu khởi tạo

* **Tài khoản mẫu:** `admin`, `giangvien` và `hocsinh01`–`hocsinh08` (sinh viên chỉ xem/nộp bài cho hồ sơ được liên kết).
* **Dữ liệu gốc:** 7 bài tập, 8 sinh viên và 2 bài nộp mẫu đã chấm cho mỗi sinh viên.
* **Bảo mật:** Các API quản lý, báo cáo, nhật ký và nội dung đáp án chỉ dành cho Teacher/Admin; không mở công khai các cổng demo. Notification Service WebSocket hiện chưa có cơ chế xác thực riêng.

---

## 6. Kiểm thử và đánh giá hệ thống

### 6.1. Kiểm thử đơn vị và đăng ký API

Khi PostgreSQL và RabbitMQ đang hoạt động:

```powershell
dotnet test tests\GradingSystem.Tests\GradingSystem.Tests.csproj

```

Lệnh thực hiện restore dependency, biên dịch backend C# và chạy các bài kiểm thử quy tắc chấm cùng đăng ký API.

### 6.2. Kiểm tra tích hợp toàn hệ thống

Tại thư mục dự án, chạy:

```powershell
.\check-system.ps1

```

Script kiểm tra trạng thái container, giao diện, API, vòng đời chấm bài, lịch sử và health của Notification Service (mỗi lần chạy tạo thêm một bài nộp mẫu mới). Để xác nhận đẩy thông báo realtime, mở giao diện web, chọn sinh viên tương ứng và nộp bài trực tiếp trên form.
