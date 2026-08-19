# Banking AI Agent - Slot Filling

Ứng dụng Spring Boot/Spring AI minh họa agent chuyển tiền chỉ gọi tool sau khi đã có đủ `senderAccountId`, `receiverAccountNumber`, `bankCode` và `amount`.

## Chạy ứng dụng

Ứng dụng mặc định dùng Ollama OpenAI-compatible API và model `qwen2.5:3b` tại `http://localhost:11434`.

```powershell
.\gradlew.bat bootRun
```

Mỗi chuỗi hội thoại phải tái sử dụng cùng một `conversationId`. Trong demo, `senderAccountId` đại diện cho dữ liệu lấy từ phiên đăng nhập; ở hệ thống thật trường này nên được lấy từ `SecurityContext`, không nhận trực tiếp từ client.

```powershell
$body1 = @{
  conversationId = "transfer-demo-01"
  senderAccountId = "ACC-001"
  message = "Chuyển giúp tôi 100k"
} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/banking/chat -ContentType application/json -Body $body1

$body2 = @{
  conversationId = "transfer-demo-01"
  senderAccountId = "ACC-001"
  message = "Tài khoản nhận là 123456 ngân hàng Techcombank"
} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/banking/chat -ContentType application/json -Body $body2
```

`MessageWindowChatMemory` trong Spring AI 2.x sử dụng repository in-memory mặc định. `MessageChatMemoryAdvisor` tự nạp/lưu lịch sử, còn `ChatMemory.CONVERSATION_ID` tách biệt bộ nhớ giữa các cuộc hội thoại.

`TransferSlotExtractor` đồng thời tạo snapshot slot có cấu trúc từ các user message trong memory. Đây là guardrail bổ sung cho model cục bộ nhỏ; tool vẫn chỉ do agent gọi và tự kiểm tra lại mọi đối số.

## Log chạy thực tế

Log dưới đây được ghi khi chạy hai request mẫu với Ollama `qwen2.5:3b`. Dòng `TOOL transfer_money CALLED` chỉ xuất hiện ở lượt thứ hai, sau khi `missingSlots=NONE`.

```text
USER [transfer-proof-01] (senderAccountId=ACC-001): Chuyển giúp tôi 100k
MEMORY [transfer-proof-01]: 0 previous message(s)
SLOTS [transfer-proof-01]: senderAccountId=ACC-001, receiverAccountNumber=MISSING, bankCode=MISSING, amount=100000, missingSlots=receiverAccountNumber,bankCode
AGENT [transfer-proof-01]: Tôi cần số tài khoản người nhận và mã ngân hàng nhận. Bạn có thể cung cấp cho tôi thông tin này không?

USER [transfer-proof-01] (senderAccountId=ACC-001): Tài khoản nhận là 123456 ngân hàng Techcombank
MEMORY [transfer-proof-01]: 2 previous message(s)
MEMORY MESSAGE [transfer-proof-01]: USER = Chuyển giúp tôi 100k
SLOTS [transfer-proof-01]: senderAccountId=ACC-001, receiverAccountNumber=123456, bankCode=TCB, amount=100000, missingSlots=NONE
TOOL transfer_money CALLED: senderAccountId=ACC-001, receiverAccountNumber=123456, bankCode=TCB, amount=100000
AGENT [transfer-proof-01]: Giao dịch số tiền 100k từ tài khoản ACC-001 đến số tài khoản 123456 của Techcombank đã được thực hiện thành công. Mã giao dịch là TXN-0FD85B3D.
```
