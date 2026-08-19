package com.example.ss06hw04.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.stereotype.Component;

/**
 * Produces a compact, deterministic slot snapshot from user turns in ChatMemory.
 * The LLM still makes the tool call; this snapshot makes the remembered values
 * explicit and provides an additional guardrail for small local models.
 */
@Component
public class TransferSlotExtractor {

    private static final Pattern RECEIVER_ACCOUNT = Pattern.compile(
            "(?iu)(?:tài\\s*khoản\\s*(?:nhận|người\\s*nhận)?|stk)\\s*(?:là|:)?\\s*(\\d{4,})");
    private static final Pattern THOUSAND_AMOUNT = Pattern.compile("(?iu)(\\d+(?:[.,]\\d+)?)\\s*k\\b");
    private static final Pattern MILLION_AMOUNT = Pattern.compile(
            "(?iu)(\\d+(?:[.,]\\d+)?)\\s*(?:triệu|million)\\b");
    private static final Pattern EXPLICIT_AMOUNT = Pattern.compile(
            "(?iu)(?:số\\s*tiền|amount)\\s*(?:là|:)?\\s*([\\d.,]+)");

    private static final Map<String, String> BANK_NAMES = Map.ofEntries(
            Map.entry("TECHCOMBANK", "TCB"),
            Map.entry("VIETCOMBANK", "VCB"),
            Map.entry("VIETINBANK", "CTG"),
            Map.entry("MB BANK", "MB"),
            Map.entry("MBBANK", "MB"),
            Map.entry("BIDV", "BIDV"),
            Map.entry("ACB", "ACB"));

    public TransferSlots extract(String senderAccountId,
                                 List<Message> rememberedMessages,
                                 String currentUserMessage) {
        String receiverAccountNumber = null;
        String bankCode = null;
        BigDecimal amount = null;

        List<String> userTurns = new ArrayList<>();
        rememberedMessages.stream()
                .filter(message -> message.getMessageType() == MessageType.USER)
                .map(Message::getText)
                .forEach(userTurns::add);
        userTurns.add(currentUserMessage);

        // Process oldest to newest so a correction in a later turn wins.
        for (String turn : userTurns) {
            String extractedReceiver = match(RECEIVER_ACCOUNT, turn);
            if (extractedReceiver != null) {
                receiverAccountNumber = extractedReceiver;
            }

            String extractedBank = extractBankCode(turn);
            if (extractedBank != null) {
                bankCode = extractedBank;
            }

            BigDecimal extractedAmount = extractAmount(turn);
            if (extractedAmount != null) {
                amount = extractedAmount;
            }
        }

        return new TransferSlots(senderAccountId, receiverAccountNumber, bankCode, amount);
    }

    private static String match(Pattern pattern, String value) {
        Matcher matcher = pattern.matcher(value);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static String extractBankCode(String turn) {
        String upperTurn = turn.toUpperCase(Locale.ROOT);
        for (var entry : BANK_NAMES.entrySet()) {
            if (upperTurn.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static BigDecimal extractAmount(String turn) {
        String value = match(THOUSAND_AMOUNT, turn);
        if (value != null) {
            return decimal(value).multiply(BigDecimal.valueOf(1_000));
        }
        value = match(MILLION_AMOUNT, turn);
        if (value != null) {
            return decimal(value).multiply(BigDecimal.valueOf(1_000_000));
        }
        value = match(EXPLICIT_AMOUNT, turn);
        return value == null ? null : decimal(value);
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value.replace(',', '.'));
    }

    public record TransferSlots(
            String senderAccountId,
            String receiverAccountNumber,
            String bankCode,
            BigDecimal amount) {

        public String promptSnapshot() {
            List<String> missing = new ArrayList<>();
            if (isBlank(senderAccountId)) {
                missing.add("senderAccountId");
            }
            if (isBlank(receiverAccountNumber)) {
                missing.add("receiverAccountNumber");
            }
            if (isBlank(bankCode)) {
                missing.add("bankCode");
            }
            if (amount == null || amount.signum() <= 0) {
                missing.add("amount");
            }

            return "senderAccountId=" + display(senderAccountId)
                    + ", receiverAccountNumber=" + display(receiverAccountNumber)
                    + ", bankCode=" + display(bankCode)
                    + ", amount=" + (amount == null ? "MISSING" : amount.toPlainString())
                    + ", missingSlots=" + (missing.isEmpty() ? "NONE" : String.join(",", missing));
        }

        private static boolean isBlank(String value) {
            return value == null || value.isBlank();
        }

        private static String display(String value) {
            return isBlank(value) ? "MISSING" : value;
        }
    }
}
