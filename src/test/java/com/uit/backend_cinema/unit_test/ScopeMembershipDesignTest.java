package com.uit.backend_cinema.unit_test;

import com.uit.backend_cinema.modules.auth.domain.entity.UserRank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** UT-15: mốc hạng tính theo tổng chi tiêu: GOLD từ 10.000.000đ, DIAMOND từ 20.000.000đ. */
class ScopeMembershipDesignTest {
    @ParameterizedTest(name = "{0}đ => {1}")
    @CsvSource({
            "0, SILVER",
            "5060250, SILVER",
            "9999999.99, SILVER",
            "10000000, GOLD",
            "19999999.99, GOLD",
            "20000000, DIAMOND",
            "60040000, DIAMOND"
    })
    @DisplayName("DEF-UI-63: hạng đổi đúng tại mốc 10 triệu và 20 triệu")
    void rankChangesExactlyAtSpendingThresholds(BigDecimal totalPaid, UserRank expectedRank) {
        assertEquals(expectedRank, UserRank.fromTotalPaid(totalPaid));
    }
}
