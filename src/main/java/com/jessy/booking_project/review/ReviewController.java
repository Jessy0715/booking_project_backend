package com.jessy.booking_project.review;

import com.jessy.booking_project.common.ApiResponse;
import com.jessy.booking_project.config.OpenApiConfig;
import com.jessy.booking_project.review.dto.ReviewCreateRequest;
import com.jessy.booking_project.review.dto.ReviewResponse;
import com.jessy.booking_project.security.AuthPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Reviews 評價")
public class ReviewController {

    private final ReviewService reviewService;

    @PostMapping("/bookings/{id}/review")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME)
    @Operation(summary = "評價預約",
            description = "需要登入，只有預約本人能評價。預約必須已核准且使用日期已過，每筆預約只能評價一次。")
    public ApiResponse<ReviewResponse> createReview(
            @Parameter(description = "預約 id", example = "1", required = true) @PathVariable Long id,
            @Valid @RequestBody ReviewCreateRequest request,
            @AuthenticationPrincipal AuthPrincipal me) {
        return ApiResponse.ok(reviewService.create(id, request, me));
    }

    @GetMapping("/rooms/{id}/reviews")
    @Operation(summary = "場地的評價列表",
            description = "不用登入。新的在前，最多 100 筆，沒有分頁。場地不存在回 404。")
    public ApiResponse<List<ReviewResponse>> listReviews(
            @Parameter(description = "場地 id", example = "1", required = true) @PathVariable Long id) {
        return ApiResponse.ok(reviewService.listByRoom(id));
    }
}
