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
GET  /audit-events?limit={1..500}
GET  /reports/dashboard?classId={id}
GET  /reports/submissions.csv?classId={id}
GET  /question-bank
POST /question-bank
DELETE /question-bank/{questionId}
GET  /exam-templates
POST /exam-templates
DELETE /exam-templates/{templateId}
GET  /exam-templates/{templateId}
POST /exam-templates/{templateId}/questions
DELETE /exam-templates/{templateId}/questions/{questionId}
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

## Lớp học và lịch học

Tab `Lớp học` cho phép tạo môn học, lớp, giảng viên, đăng ký sinh viên, phân công giảng viên và gắn bài tập vào lớp. Dữ liệu mẫu có một môn/lớp/giảng viên; các bản ghi mẫu được nạp không bị nhân đôi khi khởi động lại.

Tab `Lịch học` cho phép tạo, sửa và gỡ lịch học/lịch kiểm tra, đặt hạn nộp cho bài tập và cấu hình có chấp nhận bài trễ hay không. Nếu cho phép nộp trễ, mỗi khoảng 24 giờ bắt đầu sau hạn sẽ trừ số điểm đã cấu hình; điểm cuối không thấp hơn 0. Bài nộp lưu ảnh chụp hạn và chính sách tại thời điểm nộp để việc sửa hạn sau này không thay đổi kết quả lịch sử.

Thời gian API được truyền theo ISO-8601; giao diện chuyển thời gian nhập từ múi giờ trình duyệt sang UTC. Hiện tại hệ thống chưa có đăng nhập/phân quyền, nên các API quản lý lớp và lịch chỉ phù hợp môi trường demo nội bộ.

Tab `Nhật ký` và API `GET /audit-events` hiển thị tối đa 500 thao tác gần nhất, gồm thay đổi môn/lớp/giảng viên/danh sách lớp/bài tập, lịch/hạn nộp và tiến trình chấm. Các bản ghi được lưu cùng transaction nghiệp vụ; thao tác worker được ghi nhận với tác nhân `system`. Do chưa có xác thực, thao tác HTTP hiện được ghi nhận là `unauthenticated`, không phải danh tính người dùng đã xác minh.

Tab `Báo cáo` cung cấp số lượng bài nộp theo trạng thái, bài trễ và điểm trung bình; có thể lọc số liệu theo lớp. API CSV xuất danh sách bài nộp, trạng thái, thời gian, điểm và nhận xét; các ô có tiền tố công thức bảng tính được xử lý để tránh thực thi công thức khi mở tệp.

Tab `Ngân hàng câu hỏi` quản lý câu hỏi trắc nghiệm/tự luận ngắn và bộ đề tái sử dụng, cho phép thêm/gỡ câu hỏi và thiết lập điểm riêng trong từng bộ đề. Đây là phần quản lý nội dung đề, chưa bao gồm phát hành kỳ thi, bài làm của sinh viên hay chấm đáp án. Vì ứng dụng chưa có đăng nhập/phân quyền, các dashboard chưa giới hạn vai trò và đáp án tham khảo có thể truy cập qua API; chỉ dùng dữ liệu demo cho đến khi bổ sung bảo vệ truy cập.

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
