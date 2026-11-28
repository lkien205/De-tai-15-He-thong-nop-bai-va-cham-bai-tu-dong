# Hệ thống nộp bài và chấm bài tự động

Hệ thống minh họa luồng:

```text
Student Client -> API -> RabbitMQ -> Grading Worker -> RabbitMQ
                                                  -> Notification Service -> WebSocket -> Client
                 |                 |                      |
                 +-----------------+----------------------+
                                   PostgreSQL
```

## Công nghệ

- Java 17, Spring Boot 3.5
- PostgreSQL
- RabbitMQ
- Docker Compose
- WebSocket/STOMP cho thông báo realtime

## Khởi chạy

```powershell
cd C:\Users\ADMIN\Downloads\grading-system
docker compose up --build --remove-orphans
```

Compose chạy riêng các service:

- API và giao diện sinh viên: http://localhost:8080
- Notification Service (WebSocket): ws://localhost:8081/ws
- RabbitMQ Management: http://localhost:15672 (guest / guest)
- PostgreSQL: localhost:5432

API, Grading Worker và Notification Service là ba container độc lập, dùng chung image ứng dụng và kết nối tới PostgreSQL/RabbitMQ. Khi tắt, dùng `Ctrl+C`; dữ liệu database được giữ trong volume `postgres_data`. Có thể chạy nền bằng `docker compose up --build --remove-orphans -d`.

## API

```text
GET  /assignments
GET  /students
POST /assignments/{id}/submissions
GET  /submissions/{id}
GET  /students/{studentId}/submissions
```

Ví dụ gửi bài từ PowerShell:

```powershell
$body = @{ studentId = 1; content = "Giải thích thuật toán sắp xếp, ví dụ code và test kết quả" } | ConvertTo-Json
Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8080/assignments/1/submissions" `
  -ContentType "application/json" -Body $body
```

Submission được lưu với trạng thái `SUBMITTED`; API chỉ gửi thông điệp chấm sau khi transaction lưu bài nộp commit. Worker commit trạng thái `GRADING`, giả lập chấm, lưu điểm/nhận xét với trạng thái `GRADED`, rồi phát sự kiện kết quả vào RabbitMQ. Notification Service nhận sự kiện và gửi tới topic STOMP `/topic/students/{studentId}`.

Giao diện tại `http://localhost:8080` tự subscribe topic theo sinh viên đang chọn và cập nhật điểm khi nhận thông báo realtime. Dữ liệu mẫu gồm bảy bài tập, tám sinh viên và hai bài nộp mẫu đã chấm cho mỗi sinh viên. Dashboard hiển thị tổng số bài nộp và số bài theo từng sinh viên.

## Chạy kiểm thử

Khi PostgreSQL và RabbitMQ đang chạy (ví dụ bằng Compose), chạy:

```powershell
.\mvnw.cmd '-Duser.timezone=UTC' -B test
```

Bộ test kiểm tra khởi động API và các trạng thái/kết quả của quy tắc chấm giả lập.

## Kiểm tra nhanh toàn hệ thống

Sau khi chạy Compose, tại thư mục dự án dùng:

```powershell
.\check-system.ps1
```

Script kiểm tra container, giao diện, API, trạng thái chấm, lịch sử và sức khỏe Notification Service. Mỗi lần chạy sẽ tạo một bài nộp mẫu mới. Để xác nhận thông báo được đẩy realtime tới trình duyệt, mở giao diện, chọn sinh viên tương ứng và nộp bài từ form.
