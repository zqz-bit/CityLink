package com.citylink.order;

import com.citylink.common.ApiResponse;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.citylink.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping("/orders/by-intent/{intentId}")
    public ApiResponse<Entity.BenefitOrder> byIntent(@PathVariable String intentId) {
        return ApiResponse.ok(orders.byIntent(intentId, UserContext.required().id()));
    }

    @GetMapping("/orders/{orderNo}")
    public ApiResponse<Entity.BenefitOrder> byNo(@PathVariable String orderNo) {
        return ApiResponse.ok(orders.byOrderNo(orderNo, UserContext.required().id()));
    }

    @PostMapping("/orders/{orderNo}/pay/mock")
    public ApiResponse<Entity.BenefitOrder> pay(
            @PathVariable String orderNo,
            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey,
            @RequestBody(required = false) Dto.MockPayRequest request) {
        Dto.MockPayRequest body = request == null ? new Dto.MockPayRequest(null, null) : request;
        return ApiResponse.ok(orders.mockPay(orderNo, UserContext.required().id(), idemKey, body));
    }

    @PostMapping("/orders/{orderNo}/use")
    public ApiResponse<Entity.BenefitOrder> use(@PathVariable String orderNo) {
        return ApiResponse.ok(orders.use(orderNo, UserContext.required().id()));
    }

    @PostMapping("/payment/mock/callback")
    public ApiResponse<Entity.BenefitOrder> callback(@RequestBody Dto.PaymentCallbackRequest request) {
        return ApiResponse.ok(orders.paymentCallback(request));
    }
}
