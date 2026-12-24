package com.an.cob.ms.rail.controller;

import com.an.cob.ms.rail.dto.ConcessionCardRequest;
import com.an.cob.ms.rail.dto.ConcessionCardResponse;
import com.an.cob.ms.rail.security.SecurityAuthorizationHelper;
import com.an.cob.ms.rail.service.ConcessionCardService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/{userId}/concession-cards")
@RequiredArgsConstructor
public class ConcessionCardController {

    private final ConcessionCardService concessionCardService;
    private final SecurityAuthorizationHelper securityHelper;

    @GetMapping
    public ResponseEntity<List<ConcessionCardResponse>> listCards(
            @PathVariable("userId") String userId,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.ok(concessionCardService.listCards(userId));
    }

    @PostMapping
    public ResponseEntity<ConcessionCardResponse> addCard(
            @PathVariable("userId") String userId,
            @Valid @RequestBody ConcessionCardRequest request,
            Authentication authentication) {
        securityHelper.assertOwnerOrAdmin(userId, authentication);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(concessionCardService.addCard(userId, request));
    }
}
