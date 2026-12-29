package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.SimulatorCheckoutRequest;
import com.an.cob.ms.rail.dto.SimulatorCheckoutResponse;
import com.an.cob.ms.rail.entity.Payment;
import com.an.cob.ms.rail.exception.InvalidWebhookSignatureException;
import com.an.cob.ms.rail.gateway.HmacSignatureService;
import com.an.cob.ms.rail.service.CheckoutSimulatorService;
import com.an.cob.ms.rail.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Self-hosted Simulated Payment Gateway Checkout UI & Processor.
 * Provides a realistic Razorpay/IRCTC iPay browser experience without requiring real bank credentials.
 */
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class CheckoutController {

    private final PaymentService paymentService;
    private final CheckoutSimulatorService simulatorService;
    private final HmacSignatureService hmacSignatureService;

    @GetMapping(value = "/checkout/{orderId}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> renderCheckoutPage(
            @PathVariable("orderId") String orderId,
            @RequestParam("token") String token
    ) {
        if (!hmacSignatureService.verifyCheckoutToken(orderId, token)) {
            throw new InvalidWebhookSignatureException("Invalid or expired checkout link");
        }

        Payment payment = paymentService.getPaymentEntityByOrderId(orderId);
        return ResponseEntity.ok(buildCheckoutHtml(payment, token));
    }

    @PostMapping("/simulator/process")
    public ResponseEntity<SimulatorCheckoutResponse> processSimulatorCheckout(
            @Valid @RequestBody SimulatorCheckoutRequest request
    ) {
        return ResponseEntity.ok(simulatorService.processSimulatedCheckout(request));
    }

    private String buildCheckoutHtml(Payment p, String token) {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8" />
                    <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                    <title>IRCTC RailPay Secure Checkout</title>
                    <style>
                        * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; }
                        body { margin: 0; background: #0f172a; color: #e2e8f0; display: flex; justify-content: center; align-items: center; min-height: 100vh; padding: 20px; }
                        .card { width: 100%%; max-width: 480px; background: #1e293b; border-radius: 16px; box-shadow: 0 20px 50px rgba(0,0,0,0.5); overflow: hidden; border: 1px solid #334155; }
                        .header { background: linear-gradient(135deg, #2563eb, #1d4ed8); padding: 20px 24px; display: flex; justify-content: space-between; align-items: center; }
                        .header h1 { margin: 0; font-size: 18px; color: #fff; }
                        .badge { background: rgba(255,255,255,0.2); padding: 4px 10px; border-radius: 999px; font-size: 11px; font-weight: 600; color: #fff; }
                        .summary { padding: 16px 24px; background: #0f172a; border-bottom: 1px solid #334155; display: flex; justify-content: space-between; align-items: center; }
                        .amount { font-size: 26px; font-weight: 700; color: #38bdf8; }
                        .timer { font-size: 13px; color: #fbbf24; font-weight: 600; }
                        .body { padding: 20px 24px; }
                        .tabs { display: flex; gap: 8px; margin-bottom: 16px; }
                        .tab { flex: 1; padding: 10px; background: #0f172a; border: 1px solid #334155; color: #94a3b8; border-radius: 8px; cursor: pointer; font-weight: 600; font-size: 13px; }
                        .tab.active { background: #2563eb; border-color: #2563eb; color: #fff; }
                        .tab:hover { background: #1e293b; }
                        label { display: block; font-size: 12px; color: #94a3b8; margin: 10px 0 4px; }
                        input, select { width: 100%%; padding: 10px 12px; border-radius: 8px; border: 1px solid #334155; background: #0f172a; color: #fff; font-size: 14px; }
                        .btn { width: 100%%; margin-top: 16px; padding: 12px; border: none; border-radius: 10px; font-weight: 700; font-size: 15px; cursor: pointer; }
                        .btn-pay { background: #10b981; color: #052e16; }
                        .btn-pay:hover { background: #34d399; }
                        .demo-row { display: flex; gap: 8px; margin-top: 12px; }
                        .btn-demo { flex: 1; padding: 8px; border-radius: 8px; border: 1px solid #475569; background: #0f172a; color: #cbd5e1; font-size: 11px; cursor: pointer; }
                        .btn-demo:hover { border-color: #ef4444; color: #fca5a5; }
                        .hint { font-size: 11px; color: #64748b; margin-top: 8px; line-height: 1.5; }
                        .result { margin-top: 16px; padding: 14px; border-radius: 10px; display: none; font-size: 13px; }
                        .result.ok { background: #064e3b; border: 1px solid #10b981; color: #a7f3d0; }
                        .result.err { background: #7f1d1d; border: 1px solid #ef4444; color: #fecaca; }
                        .hidden { display: none; }
                    </style>
                </head>
                <body>
                    <div class="card">
                        <div class="header">
                            <div>
                                <h1>IRCTC RailPay Checkout</h1>
                                <div style="font-size:12px;color:#dbeafe;margin-top:2px;">Order: %s</div>
                            </div>
                            <span class="badge">SANDBOX</span>
                        </div>
                
                        <div class="summary">
                            <div>
                                <div style="font-size:11px;color:#94a3b8;">Total Payable (Fare %s + Fee %s)</div>
                                <div class="amount">Rs %s</div>
                            </div>
                            <div class="timer" id="timer">05:00</div>
                        </div>
                
                        <div class="body">
                            <div class="tabs">
                                <button class="tab active" onclick="selectTab('UPI', this)">UPI</button>
                                <button class="tab" onclick="selectTab('CREDIT_CARD', this)">Card</button>
                                <button class="tab" onclick="selectTab('NET_BANKING', this)">NetBanking</button>
                                <button class="tab" onclick="selectTab('EWALLET', this)">eWallet</button>
                            </div>
                
                            <div id="pane-UPI">
                                <label>UPI ID (VPA)</label>
                                <input id="upiId" value="success@irctc" placeholder="name@upi" />
                                <div class="hint">Test UPI IDs: <b>success@irctc</b> (Approve) &bull; <b>fail@irctc</b> (Reject)</div>
                            </div>
                
                            <div id="pane-CREDIT_CARD" class="hidden">
                                <label>Card Number</label>
                                <input id="cardNumber" value="4111 1111 1111 4242" />
                                <label>3DS OTP (Demo)</label>
                                <input id="otp" value="123456" />
                                <div class="hint">Test Cards: <b>...4242</b> Success &bull; <b>...0002</b> Insufficient Funds &bull; <b>...0099</b> Declined &bull; OTP: <b>123456</b></div>
                            </div>
                
                            <div id="pane-NET_BANKING" class="hidden">
                                <label>Select Bank</label>
                                <select id="bankCode">
                                    <option value="SBI">State Bank of India</option>
                                    <option value="HDFC">HDFC Bank</option>
                                    <option value="ICICI">ICICI Bank</option>
                                    <option value="AXIS">Axis Bank</option>
                                </select>
                            </div>
                
                            <div id="pane-EWALLET" class="hidden">
                                <div class="hint">Instant debit from IRCTC eWallet (0%% fee, instant refunds on cancellation).</div>
                            </div>
                
                            <button class="btn btn-pay" id="payBtn" onclick="submitPayment(null)">Pay %s %s Securely</button>
                
                            <div class="demo-row">
                                <button class="btn-demo" onclick="submitPayment('INSUFFICIENT_FUNDS')">Simulate Insufficient Funds</button>
                                <button class="btn-demo" onclick="submitPayment('BANK_DECLINED')">Simulate Bank Decline</button>
                            </div>
                
                            <div class="result" id="resultBox"></div>
                        </div>
                    </div>
                
                    <script>
                        const ORDER_ID = '%s';
                        const TOKEN = '%s';
                        const EXPIRES_AT = %s;
                        let selectedMethod = 'UPI';
                
                        function selectTab(method, btn) {
                            selectedMethod = method;
                            document.querySelectorAll('.tab').forEach(t => t.classList.remove('active'));
                            btn.classList.add('active');
                            ['UPI', 'CREDIT_CARD', 'NET_BANKING', 'EWALLET'].forEach(m => {
                                document.getElementById('pane-' + m).classList.toggle('hidden', m !== method);
                            });
                        }
                
                        function updateTimer() {
                            const rem = Math.max(0, Math.floor((EXPIRES_AT - Date.now()) / 1000));
                            const m = String(Math.floor(rem / 60)).padStart(2, '0');
                            const s = String(rem %% 60).padStart(2, '0');
                            document.getElementById('timer').textContent = rem > 0 ? 'Hold: ' + m + ':' + s : 'HOLD EXPIRED';
                        }
                
                        updateTimer();
                        setInterval(updateTimer, 1000);
                
                        async function submitPayment(forceOutcome) {
                            const btn = document.getElementById('payBtn');
                            const box = document.getElementById('resultBox');
                            btn.disabled = true;
                            btn.textContent = 'Contacting Bank Gateway...';
                            box.style.display = 'none';
                
                            try {
                                const res = await fetch('/api/v1/payments/simulator/process', {
                                    method: 'POST',
                                    headers: { 'Content-Type': 'application/json' },
                                    body: JSON.stringify({
                                        orderId: ORDER_ID,
                                        token: TOKEN,
                                        paymentMethod: selectedMethod,
                                        upiId: document.getElementById('upiId').value,
                                        cardNumber: document.getElementById('cardNumber').value,
                                        otp: document.getElementById('otp').value,
                                        bankCode: document.getElementById('bankCode').value,
                                        forceOutcome: forceOutcome
                                    })
                                });
                
                                const data = await res.json();
                                box.style.display = 'block';
                
                                if (res.ok && data.status === 'SUCCESS') {
                                    box.className = 'result ok';
                                    box.innerHTML = '<b>Payment Successful!</b><br/>Ref: ' + data.providerPaymentId + '<br/>Booking ' + data.bookingId + ' confirmation in progress.';
                                } else {
                                    box.className = 'result err';
                                    box.innerHTML = '<b>Status: ' + (data.status || 'ERROR') + '</b><br/>' + (data.message || data.detail || 'Payment failed');
                                }
                            } catch (e) {
                                box.style.display = 'block';
                                box.className = 'result err';
                                box.textContent = 'Network error contacting payment gateway';
                            } finally {
                                btn.disabled = false;
                                btn.textContent = 'Pay %s %s Securely';
                            }
                        }
                    </script>
                </body>
                </html>
                """.formatted(
                p.getProviderOrderId(),
                p.getProvider().name(),
                p.getAmount().toPlainString(),
                p.getConvenienceFee().toPlainString(),
                p.getCurrency(),
                p.getTotalAmount().toPlainString(),
                p.getCurrency(),
                p.getTotalAmount().toPlainString(),
                p.getProviderOrderId(),
                token,
                p.getExpiresAt().toEpochMilli(),
                p.getCurrency(),
                p.getTotalAmount().toPlainString()
        );
    }
}