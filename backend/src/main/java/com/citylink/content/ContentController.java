package com.citylink.content;

import com.citylink.common.ApiResponse;
import com.citylink.model.Dto;
import com.citylink.model.Entity;
import com.citylink.security.UserContext;
import com.citylink.social.SocialService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ContentController {
    private final ContentService content;
    private final SocialService social;

    public ContentController(ContentService content, SocialService social) {
        this.content = content;
        this.social = social;
    }

    @PostMapping("/stories")
    public ApiResponse<Entity.ExperienceStory> publish(@RequestBody Dto.StoryCreateRequest request) {
        return ApiResponse.ok(content.publish(UserContext.required().id(), request));
    }

    @GetMapping("/stories/{id}")
    public ApiResponse<Entity.ExperienceStory> story(@PathVariable long id) {
        return ApiResponse.ok(content.detail(id));
    }

    @PostMapping("/stories/{id}/like")
    public ApiResponse<Map<String, Object>> like(@PathVariable long id) {
        return ApiResponse.ok(content.toggleLike(UserContext.required().id(), id));
    }

    @PostMapping("/stories/{id}/comments")
    public ApiResponse<Entity.StoryComment> comment(@PathVariable long id, @RequestBody Dto.CommentCreateRequest request) {
        return ApiResponse.ok(content.comment(UserContext.required().id(), id, request));
    }

    @PostMapping("/social/follow")
    public ApiResponse<Map<String, Object>> follow(@RequestBody Dto.FollowRequest request) {
        return ApiResponse.ok(social.follow(UserContext.required().id(), request));
    }

    @DeleteMapping("/social/follow")
    public ApiResponse<Map<String, Object>> unfollow(@RequestBody Dto.FollowRequest request) {
        return ApiResponse.ok(social.unfollow(UserContext.required().id(), request));
    }

    @GetMapping("/social/common-follows")
    public ApiResponse<Set<String>> common(@RequestParam long targetUserId) {
        return ApiResponse.ok(social.commonFollows(UserContext.required().id(), targetUserId));
    }

    @GetMapping("/feed")
    public ApiResponse<List<Dto.FeedItem>> feed(
            @RequestParam(required = false) Double lastScore,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResponse.ok(social.feed(UserContext.required().id(), lastScore, pageSize));
    }
}
