package com.citylink.message;

public final class KafkaTopics {
    public static final String FLASH_CLAIM_ACCEPTED = "flash.claim.accepted";
    public static final String ORDER_CREATED = "order.created";
    public static final String ORDER_PAID = "order.paid";
    public static final String ORDER_EXPIRE_REQUESTED = "order.expire.requested";
    public static final String STORY_PUBLISHED = "content.story.published";
    public static final String AI_TASK_REQUESTED = "ai.task.requested";
    public static final String AI_TASK_COMPLETED = "ai.task.completed";
    public static final String USER_BEHAVIOR_LOGGED = "user.behavior.logged";

    private KafkaTopics() {
    }
}
