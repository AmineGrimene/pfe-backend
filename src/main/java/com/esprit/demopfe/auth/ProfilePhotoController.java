package com.esprit.demopfe.auth;

import com.esprit.demopfe.user.ProfilePhotoService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
public class ProfilePhotoController {
    private final ProfilePhotoService photos;

    public ProfilePhotoController(ProfilePhotoService photos) {
        this.photos = photos;
    }

    @PutMapping(path = "/auth/me/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LoginResponse.UserResponse upload(@AuthenticationPrincipal Jwt jwt,
                                             @RequestParam("file") MultipartFile file) {
        return LoginResponse.UserResponse.from(photos.upload(Long.parseLong(jwt.getSubject()), file));
    }

    @DeleteMapping("/auth/me/photo")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt) {
        photos.delete(Long.parseLong(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    @GetMapping({"/auth/me/photo", "/users/{userId}/photo"})
    public ResponseEntity<byte[]> read(@AuthenticationPrincipal Jwt jwt,
                                       @PathVariable(required = false) Long userId) {
        long actorId = Long.parseLong(jwt.getSubject());
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.noStore().cachePrivate())
                .body(photos.read(actorId, userId == null ? actorId : userId));
    }
}
