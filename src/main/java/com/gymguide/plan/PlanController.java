package com.gymguide.plan;

import com.gymguide.plan.PlanDtos.Alternative;
import com.gymguide.plan.PlanDtos.LogRequest;
import com.gymguide.plan.PlanDtos.SwapRequest;
import com.gymguide.plan.PlanDtos.WeekView;
import com.gymguide.security.AuthUser;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** All endpoints are scoped to the authenticated user — no user ids ever come from the client. */
@RestController
@RequestMapping("/api/plan")
public class PlanController {

    private final PlanService plans;

    public PlanController(PlanService plans) {
        this.plans = plans;
    }

    @GetMapping("/current")
    public WeekView current(@AuthenticationPrincipal AuthUser user) {
        return plans.currentWeek(user.id());
    }

    @PostMapping("/regenerate")
    public WeekView regenerate(@AuthenticationPrincipal AuthUser user) {
        return plans.regenerate(user.id());
    }

    @PostMapping("/days/{day}/start")
    public WeekView start(@AuthenticationPrincipal AuthUser user, @PathVariable int day) {
        return plans.start(user.id(), day);
    }

    @PostMapping("/days/{day}/exercises/{slot}")
    public WeekView log(@AuthenticationPrincipal AuthUser user, @PathVariable int day, @PathVariable int slot,
                        @Valid @RequestBody LogRequest req) {
        return plans.log(user.id(), day, slot, req);
    }

    @PostMapping("/days/{day}/complete")
    public WeekView complete(@AuthenticationPrincipal AuthUser user, @PathVariable int day) {
        return plans.complete(user.id(), day);
    }

    @PostMapping("/days/{day}/reset")
    public WeekView reset(@AuthenticationPrincipal AuthUser user, @PathVariable int day) {
        return plans.reset(user.id(), day);
    }

    @GetMapping("/days/{day}/exercises/{slot}/alternatives")
    public List<Alternative> alternatives(@AuthenticationPrincipal AuthUser user, @PathVariable int day, @PathVariable int slot) {
        return plans.alternatives(user.id(), day, slot);
    }

    @PostMapping("/catch-up/{id}")
    public WeekView catchUp(@AuthenticationPrincipal AuthUser user, @PathVariable java.util.UUID id,
                            @Valid @RequestBody LogRequest req) {
        return plans.logCatchUp(user.id(), id, req);
    }

    @PostMapping("/days/{day}/exercises/{slot}/swap")
    public WeekView swap(@AuthenticationPrincipal AuthUser user, @PathVariable int day, @PathVariable int slot,
                         @Valid @RequestBody SwapRequest req) {
        return plans.swap(user.id(), day, slot, req.exerciseId());
    }
}
