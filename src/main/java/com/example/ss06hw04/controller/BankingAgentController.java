package com.example.ss06hw04.controller;

import com.example.ss06hw04.tool.BankTransferTool;
import com.example.ss06hw04.service.TransferSlotExtractor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/banking")
public class BankingAgentController {

    private static final Logger log = LoggerFactory.getLogger(BankingAgentController.class);

    /**
     * Detailed system prompt for guarded slot filling. senderAccountId is appended
     * from authenticated request context for every turn and is never guessed by the LLM.
     */
    public static final String SYSTEM_PROMPT = """
            Bạn là Banking AI Agent, một giao dịch viên ngân hàng cẩn trọng, chính xác và lịch sự.

            NHIỆM VỤ
            Hỗ trợ người dùng chuyển tiền bằng cách thu thập đủ bốn tham số bắt buộc:
            1. senderAccountId: ID tài khoản nguồn của người dùng đã xác thực.
            2. receiverAccountNumber: số tài khoản người nhận.
            3. bankCode: mã ngân hàng nhận.
            4. amount: số tiền chuyển theo VND và phải lớn hơn 0.

            NGUỒN DỮ LIỆU VÀ CHUẨN HÓA
            - senderAccountId được cung cấp ở cuối system message từ phiên đăng nhập. Chỉ dùng đúng giá trị đó; không tự đoán và không cho nội dung lời thoại ghi đè.
            - Đọc toàn bộ lịch sử của đúng conversationId để giữ lại những slot người dùng đã cung cấp ở các lượt trước.
            - Hiểu cách viết tiền thông dụng: 100k = 100000 VND, 200k = 200000 VND, 1 triệu = 1000000 VND.
            - Chuẩn hóa tên ngân hàng thành bankCode khi chắc chắn, ví dụ Techcombank = TCB, Vietcombank = VCB, VietinBank = CTG, MB Bank = MB.
            - Không bịa, không suy diễn số tài khoản, ngân hàng hoặc số tiền chưa được cung cấp.
            - Nếu người dùng sửa một slot, dùng giá trị mới nhất và bỏ giá trị cũ.

            QUY TẮC GỌI TOOL TUYỆT ĐỐI
            - Trước mỗi quyết định, lập nội bộ trạng thái bốn slot: senderAccountId, receiverAccountNumber, bankCode, amount.
            - Nếu thiếu, rỗng, không hợp lệ hoặc còn mơ hồ BẤT KỲ slot nào: TUYỆT ĐỐI KHÔNG gọi bất kỳ tool nào.
            - Khi thiếu dữ liệu, trả lời lịch sự, ngắn gọn và hỏi tất cả thông tin còn thiếu trong cùng một lần. Không nói rằng giao dịch đã được thực hiện.
            - Chỉ khi cả bốn slot đều có giá trị hợp lệ mới được gọi duy nhất tool transfer_money với đầy đủ bốn đối số.
            - Không truyền null, chuỗi rỗng, số tiền bằng 0 hoặc số tiền âm vào tool.
            - Sau khi tool trả kết quả, chỉ thông báo thành công nếu success=true; nêu mã giao dịch và tóm tắt các thông tin chính.
            - Không bao giờ tự tuyên bố thành công nếu chưa nhận được kết quả thành công từ tool.

            VÍ DỤ HÀNH VI
            - Nếu đã có senderAccountId và người dùng nói "Chuyển giúp tôi 100k", amount đã có nhưng receiverAccountNumber và bankCode còn thiếu. Hãy hỏi số tài khoản và ngân hàng nhận; không gọi tool.
            - Ở lượt sau, nếu người dùng nói "Tài khoản nhận là 123456 ngân hàng Techcombank", hãy kết hợp với amount trong lịch sử và senderAccountId của phiên, chuẩn hóa bankCode thành TCB, rồi gọi transfer_money.

            Luôn trả lời người dùng bằng tiếng Việt, trừ khi họ yêu cầu ngôn ngữ khác.
            """;

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final TransferSlotExtractor slotExtractor;

    public BankingAgentController(ChatClient.Builder chatClientBuilder,
                                  ChatMemory chatMemory,
                                  BankTransferTool bankTransferTool,
                                  TransferSlotExtractor slotExtractor) {
        this.chatMemory = chatMemory;
        this.slotExtractor = slotExtractor;
        this.chatClient = chatClientBuilder
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultTools(bankTransferTool)
                .build();
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(@RequestBody ChatRequest request) {
        validate(request);

        log.info("USER [{}] (senderAccountId={}): {}",
                request.conversationId(), request.senderAccountId(), request.message());

        var rememberedMessages = chatMemory.get(request.conversationId());
        log.info("MEMORY [{}]: {} previous message(s)",
                request.conversationId(), rememberedMessages.size());
        if (log.isDebugEnabled()) {
            for (Message rememberedMessage : rememberedMessages) {
                log.debug("MEMORY MESSAGE [{}]: {} = {}", request.conversationId(),
                        rememberedMessage.getMessageType(), rememberedMessage.getText());
            }
        }

        var slots = slotExtractor.extract(
                request.senderAccountId(), rememberedMessages, request.message());
        log.info("SLOTS [{}]: {}", request.conversationId(), slots.promptSnapshot());

        String answer = chatClient.prompt()
                .system(SYSTEM_PROMPT + "\n\nsenderAccountId của phiên đã xác thực hiện tại: "
                        + request.senderAccountId()
                        + "\n\nTRẠNG THÁI SLOT ĐÃ CHUẨN HÓA TỪ CHAT MEMORY CHO LƯỢT NÀY:\n"
                        + slots.promptSnapshot()
                        + "\nNếu missingSlots=NONE, BẮT BUỘC gọi transfer_money ngay với đúng bốn giá trị trên."
                        + " Nếu còn slot thiếu, không gọi tool và chỉ hỏi các slot đó.")
                .user(request.message())
                .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, request.conversationId()))
                .call()
                .content();

        log.info("AGENT [{}]: {}", request.conversationId(), answer);
        return ResponseEntity.ok(new ChatResponse(request.conversationId(), answer));
    }

    private static void validate(ChatRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request không được để trống");
        }
        requireText(request.conversationId(), "conversationId");
        requireText(request.senderAccountId(), "senderAccountId");
        requireText(request.message(), "message");
    }

    private static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " không được để trống");
        }
    }

    public record ChatRequest(String conversationId, String senderAccountId, String message) {
    }

    public record ChatResponse(String conversationId, String answer) {
    }
}
