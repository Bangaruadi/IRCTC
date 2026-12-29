package com.an.cob.ms.rail.service;

import com.an.cob.ms.rail.dto.PaymentMethod;
import com.an.cob.ms.rail.dto.PaymentMethodOptionDto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Computes payment method convenience fees and refund settlement SLAs:
 * - UPI: 0%
 * - Credit/Debit Card: 1.8% + 18% GST
 * - NetBanking: INR 10 flat + 18% GST
 * - IRCTC eWallet: 0% (Instant refund)
 * - Pay Later: 1.5% + 18% GST
 */
@Service
public class ConvenienceFeeService {

    private static final BigDecimal GST_RATE = new BigDecimal("0.18");
    private static final BigDecimal CARD_RATE = new BigDecimal("0.018");
    private static final BigDecimal PAY_LATER_RATE = new BigDecimal("0.015");
    private static final BigDecimal NET_BANKING_FLAT = new BigDecimal("10.00");

    public BigDecimal calculateConvenienceFee(BigDecimal baseAmount, PaymentMethod method) {
        if (baseAmount == null || method == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return switch (method) {
            case UPI, EWALLET -> BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            case CREDIT_CARD, DEBIT_CARD -> applyGst(baseAmount.multiply(CARD_RATE));
            case NET_BANKING -> applyGst(NET_BANKING_FLAT);
            case PAY_LATER -> applyGst(baseAmount.multiply(PAY_LATER_RATE));
        };
    }

    public String estimatedRefundSettlement(PaymentMethod method) {
        if (method == null) {
            return "T+3_DAYS";
        }
        return switch (method) {
            case EWALLET -> "INSTANT";
            case UPI -> "T+1_DAY";
            case DEBIT_CARD, CREDIT_CARD, PAY_LATER -> "T+2_DAYS";
            case NET_BANKING -> "T+5_DAYS";
        };
    }

    public List<PaymentMethodOptionDto> listAvailableMethods() {
        return List.of(
                new PaymentMethodOptionDto(
                        PaymentMethod.UPI, "UPI (GPay / PhonePe / BHIM)", "0% Convenience Fee",
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, "T+1_DAY"),
                new PaymentMethodOptionDto(
                        PaymentMethod.CREDIT_CARD, "Credit Card (Visa / Mastercard / RuPay)", "1.8% + 18% GST",
                        BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("18.00"), false, "T+2_DAYS"),
                new PaymentMethodOptionDto(
                        PaymentMethod.DEBIT_CARD, "Debit Card (Tokenized)", "1.8% + 18% GST",
                        new BigDecimal("1.80"), BigDecimal.ZERO, new BigDecimal("18.00"), false, "T+2_DAYS"),
                new PaymentMethodOptionDto(
                        PaymentMethod.NET_BANKING, "NetBanking (SBI / HDFC / ICICI / Axis)", "INR 10 flat + 18% GST",
                        BigDecimal.ZERO, NET_BANKING_FLAT, new BigDecimal("18.00"), false, "T+5_DAYS"),
                new PaymentMethodOptionDto(
                        PaymentMethod.EWALLET, "IRCTC eWallet", "0% Fee - Instant Refund",
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, true, "INSTANT"),
                new PaymentMethodOptionDto(
                        PaymentMethod.PAY_LATER, "Pay Later (Simpl / LazyPay)", "1.5% + 18% GST",
                        new BigDecimal("1.50"), BigDecimal.ZERO, new BigDecimal("18.00"), false, "T+2_DAYS")
        );
    }

    private BigDecimal applyGst(BigDecimal rawFee) {
        return rawFee.add(rawFee.multiply(GST_RATE)).setScale(2, RoundingMode.HALF_UP);
    }
}