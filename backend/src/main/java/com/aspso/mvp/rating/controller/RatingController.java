package com.aspso.mvp.rating.controller;

import com.aspso.mvp.rating.dto.RatingDto;
import com.aspso.mvp.rating.service.RatingService;
import com.aspso.mvp.common.dto.BaseResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sessions")
public class RatingController {

    private final RatingService ratingService;

    public RatingController(RatingService ratingService) {
        this.ratingService = ratingService;
    }

    @GetMapping("/{sessionId}/rating")
    public ResponseEntity<BaseResponse<RatingDto>> getRating(@AuthenticationPrincipal UserDetails userDetails,
                                                             @PathVariable Long sessionId) {
        RatingDto rating = ratingService.calculateRating(sessionId);
        return ResponseEntity.ok(BaseResponse.ok(rating));
    }

    @GetMapping("/{sessionId}/rating/export.csv")
    public ResponseEntity<byte[]> exportCsv(@AuthenticationPrincipal UserDetails userDetails,
                                            @PathVariable Long sessionId) {
        RatingDto rating = ratingService.calculateRating(sessionId);

        StringBuilder csv = new StringBuilder();
        csv.append("Место,Участник,Гость,Рейтинг,Баллы,Ошибки,Попытки,Время(сек),Финиш\n");
        for (var entry : rating.entries()) {
            csv.append(entry.place()).append(",");
            csv.append(entry.displayName()).append(",");
            csv.append(entry.isGuest()).append(",");
            csv.append(entry.compositeRating()).append(",");
            csv.append(entry.score()).append(",");
            csv.append(entry.errorCount()).append(",");
            csv.append(entry.totalAttempts()).append(",");
            csv.append(entry.elapsedSec()).append(",");
            csv.append(entry.finished()).append("\n");
        }

        byte[] content = csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=rating_session_" + sessionId + ".csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(content);
    }
}
