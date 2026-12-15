package com.gymguide.profile;

import com.gymguide.profile.ProfileDtos.ProfileUpdate;
import com.gymguide.profile.ProfileDtos.ProfileView;
import com.gymguide.security.AuthUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    public ProfileView get(@AuthenticationPrincipal AuthUser user) {
        return profiles.view(user.id());
    }

    @PutMapping
    public ProfileView update(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ProfileUpdate req) {
        return profiles.update(user.id(), req);
    }
}
