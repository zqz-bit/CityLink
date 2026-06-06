package com.citylink.job;

import com.citylink.order.OrderService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OrderTimeoutJob {
    private final OrderService orders;

    public OrderTimeoutJob(OrderService orders) {
        this.orders = orders;
    }

    @Scheduled(fixedDelay = 30_000)
    public void closeExpired() {
        orders.closeExpiredOrders();
    }
}
