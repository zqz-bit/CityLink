package com.citylink.growth;

import com.citylink.common.ApiResponse;
import com.citylink.security.UserContext;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/growth")
public class GrowthController {
    private final GrowthService growth;

    public GrowthController(GrowthService growth) {
        this.growth = growth;
    }

    @PostMapping("/checkin")
    public ApiResponse<Map<String, Object>> checkin() {
        return ApiResponse.ok(growth.checkin(UserContext.required().id()));
    }

    @GetMapping("/checkin/month")
    public ApiResponse<List<Boolean>> month(@RequestParam String yyyyMM) {
        return ApiResponse.ok(growth.month(UserContext.required().id(), yyyyMM));
    }
}
