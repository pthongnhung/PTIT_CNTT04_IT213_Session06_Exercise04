package com.example.ss06hw04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import com.example.ss06hw04.service.TransferSlotExtractor;
import com.example.ss06hw04.tool.BankTransferTool;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;

class Ss06Hw04ApplicationTests {

    @Test
    void transferToolAcceptsAllRequiredSlots() {
        var result = new BankTransferTool().transferMoney(
                "ACC-001", "123456", "Techcombank", new BigDecimal("100000"));

        assertThat(result.success()).isTrue();
        assertThat(result.bankCode()).isEqualTo("TCB");
        assertThat(result.amount()).isEqualByComparingTo("100000");
    }

    @Test
    void transferToolRejectsMissingOrInvalidSlots() {
        var tool = new BankTransferTool();

        assertThatThrownBy(() -> tool.transferMoney(
                "ACC-001", " ", "TCB", new BigDecimal("100000")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("receiverAccountNumber");

        assertThatThrownBy(() -> tool.transferMoney(
                "ACC-001", "123456", "TCB", BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("amount");
    }

    @Test
    void slotExtractorCombinesCurrentTurnWithChatMemory() {
        var extractor = new TransferSlotExtractor();

        var slots = extractor.extract(
                "ACC-001",
                List.of(new UserMessage("Chuyển giúp tôi 100k")),
                "Tài khoản nhận là 123456 ngân hàng Techcombank");

        assertThat(slots.senderAccountId()).isEqualTo("ACC-001");
        assertThat(slots.receiverAccountNumber()).isEqualTo("123456");
        assertThat(slots.bankCode()).isEqualTo("TCB");
        assertThat(slots.amount()).isEqualByComparingTo("100000");
        assertThat(slots.promptSnapshot()).contains("missingSlots=NONE");
    }
}
