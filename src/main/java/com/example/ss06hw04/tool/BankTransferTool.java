package com.example.ss06hw04.tool;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class BankTransferTool {

    private static final Logger log = LoggerFactory.getLogger(BankTransferTool.class);

    private static final Map<String, String> BANK_CODES = Map.ofEntries(
            Map.entry("TECHCOMBANK", "TCB"),
            Map.entry("TCB", "TCB"),
            Map.entry("VIETCOMBANK", "VCB"),
            Map.entry("VCB", "VCB"),
            Map.entry("BIDV", "BIDV"),
            Map.entry("VIETINBANK", "CTG"),
            Map.entry("CTG", "CTG"),
            Map.entry("MBBANK", "MB"),
            Map.entry("MB BANK", "MB"),
            Map.entry("MB", "MB"),
            Map.entry("ACB", "ACB"));

    @Tool(name = "transfer_money", description = "Chuyển tiền khi và chỉ khi đã có đủ senderAccountId, receiverAccountNumber, bankCode và amount. Không được gọi tool nếu bất kỳ trường nào còn thiếu.")
    public TransferResult transferMoney(
            @ToolParam(description = "ID tài khoản nguồn của người dùng đã xác thực", required = true)
            String senderAccountId,
            @ToolParam(description = "Số tài khoản người nhận", required = true)
            String receiverAccountNumber,
            @ToolParam(description = "Mã ngân hàng nhận, ví dụ TCB cho Techcombank", required = true)
            String bankCode,
            @ToolParam(description = "Số tiền VND, phải lớn hơn 0; ví dụ 100k là 100000", required = true)
            BigDecimal amount) {

        requireText(senderAccountId, "senderAccountId");
        requireText(receiverAccountNumber, "receiverAccountNumber");
        requireText(bankCode, "bankCode");
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("amount phải lớn hơn 0");
        }

        String normalizedBankCode = normalizeBankCode(bankCode);
        String transactionId = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        log.info("TOOL transfer_money CALLED: senderAccountId={}, receiverAccountNumber={}, bankCode={}, amount={}",
                senderAccountId, receiverAccountNumber, normalizedBankCode, amount.toPlainString());

        // Demo only: replace this block with a call to the bank's transaction service.
        return new TransferResult(
                true,
                transactionId,
                senderAccountId,
                receiverAccountNumber,
                normalizedBankCode,
                amount,
                Instant.now(),
                "Giao dịch thành công");
    }

    private static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " không được để trống");
        }
    }

    private static String normalizeBankCode(String bankCode) {
        String key = bankCode.trim().toUpperCase(Locale.ROOT);
        return BANK_CODES.getOrDefault(key, key);
    }

    public record TransferResult(
            boolean success,
            String transactionId,
            String senderAccountId,
            String receiverAccountNumber,
            String bankCode,
            BigDecimal amount,
            Instant createdAt,
            String message) {
    }
}
