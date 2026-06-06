package com.citylink.campaign;

import com.citylink.common.ApiResponse;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.citylink.security.UserContext;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CampaignController {
    private final CampaignService campaigns;

    public CampaignController(CampaignService campaigns) {
        this.campaigns = campaigns;
    }

    @GetMapping("/api/campaigns/active")
    public ApiResponse<List<Entity.BenefitCampaign>> active(@RequestParam(required = false) String cityCode) {
        return ApiResponse.ok(campaigns.active(cityCode));
    }

    @GetMapping("/api/campaigns/{id}")
    public ApiResponse<Entity.BenefitCampaign> detail(@PathVariable long id) {
        return ApiResponse.ok(campaigns.detail(id));
    }

    @PostMapping("/api/admin/campaigns")
    public ApiResponse<Entity.BenefitCampaign> create(@RequestBody Dto.CampaignCreateRequest request) {
        return ApiResponse.ok(campaigns.create(request));
    }

    @PostMapping("/api/admin/campaigns/{id}/publish")
    public ApiResponse<Entity.BenefitCampaign> publish(@PathVariable long id) {
        return ApiResponse.ok(campaigns.publish(id));
    }

    @PostMapping("/api/flash/campaigns/{id}/claim")
    public ApiResponse<Dto.ClaimResponse> claim(
            @PathVariable long id,
            @RequestHeader("Idempotency-Key") String idemKey) {
        return ApiResponse.ok(campaigns.claim(id, idemKey, UserContext.required()));
    }
}
