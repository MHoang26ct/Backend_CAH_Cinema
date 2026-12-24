package com.uit.backend_cinema.modules.auth.domain.entity;

import java.math.BigDecimal;

/**
 * Hạng thành viên, xét theo tổng chi tiêu ròng (total_paid):
 * <ul>
 *   <li>SILVER  : dưới 10.000.000đ</li>
 *   <li>GOLD    : từ 10.000.000đ</li>
 *   <li>DIAMOND : từ 20.000.000đ</li>
 * </ul>
 * Không xét theo điểm: điểm đã làm tròn (40.000đ = 1 điểm) nên có thể lên hạng trước mốc.
 */
public enum UserRank {
    SILVER(new BigDecimal("0.02"), 0L),
    GOLD(new BigDecimal("0.03"), Threshold.GOLD),
    DIAMOND(new BigDecimal("0.05"), Threshold.DIAMOND);

    /** Hằng số biên dịch để câu UPDATE trong JpaUserRepository dùng chung mốc với enum. */
    public static final class Threshold {
        public static final long GOLD = 10_000_000L;
        public static final long DIAMOND = 20_000_000L;

        private Threshold() {
        }
    }

    private final BigDecimal discountRate;
    private final BigDecimal minTotalPaid;

    UserRank(BigDecimal discountRate, long minTotalPaid) {
        this.discountRate = discountRate;
        this.minTotalPaid = BigDecimal.valueOf(minTotalPaid);
    }

    public BigDecimal getDiscountRate() {
        return discountRate;
    }

    /** Tổng chi tiêu tối thiểu để đạt hạng này. */
    public BigDecimal getMinTotalPaid() {
        return minTotalPaid;
    }

    /** Hạng kế tiếp, hoặc {@code null} nếu đã ở hạng cao nhất. */
    public UserRank next() {
        return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
    }

    public static UserRank fromTotalPaid(BigDecimal totalPaid) {
        if (totalPaid.compareTo(DIAMOND.minTotalPaid) >= 0) return DIAMOND;
        if (totalPaid.compareTo(GOLD.minTotalPaid) >= 0)    return GOLD;
        return SILVER;
    }
}
