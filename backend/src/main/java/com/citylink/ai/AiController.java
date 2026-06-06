package com.citylink.ai;

import com.citylink.common.ApiResponse;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.citylink.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {
    private final AiService ai;

    public AiController(AiService ai) {
        this.ai = ai;
    }

    @PostMapping("/trip-plan")
    public ApiResponse<Dto.AiResult> tripPlan(@RequestBody Dto.TripPlanRequest request) {
        return ApiResponse.ok(ai.submitTripPlan(UserContext.required().id(), request));
    }

    @GetMapping("/tasks/{taskNo}")
    public ApiResponse<Entity.AiTask> task(@PathVariable String taskNo) {
        return ApiResponse.ok(ai.task(UserContext.required().id(), taskNo));
    }

    @PostMapping("/merchant/campaign-copy")
    public ApiResponse<Dto.AiResult> campaignCopy(@RequestBody Dto.CampaignCopyRequest request) {
        return ApiResponse.ok(ai.campaignCopy(UserContext.required().id(), request));
    }

    @PostMapping("/stories/{storyId}/summary")
    public ApiResponse<Dto.AiResult> summary(@PathVariable long storyId) {
        return ApiResponse.ok(ai.storySummary(UserContext.required().id(), storyId));
    }
}
