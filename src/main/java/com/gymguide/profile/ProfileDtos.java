package com.gymguide.profile;

import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.Sex;
import com.gymguide.plan.domain.Enums.SplitType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ProfileDtos {

    private ProfileDtos() {
    }

    public record ProfileUpdate(
            @Size(max = 40, message = "Name is too long") String displayName,
            @NotNull(message = "Enter your height") @DecimalMin(value = "120", message = "Height must be 120–230 cm") @DecimalMax(value = "230", message = "Height must be 120–230 cm") Double heightCm,
            @NotNull(message = "Enter your weight") @DecimalMin(value = "35", message = "Weight must be 35–250 kg") @DecimalMax(value = "250", message = "Weight must be 35–250 kg") Double weightKg,
            @NotNull(message = "Enter your age") @Min(value = 14, message = "You must be at least 14") @Max(value = 90, message = "Age must be 90 or less") Integer age,
            @NotNull(message = "Select an option") Sex sex,
            @NotNull(message = "Pick your experience") Experience experience,
            @NotNull(message = "Pick a main goal") Goal primaryGoal,
            Goal secondaryGoal,
            @NotNull(message = "Pick a split") SplitType split,
            @NotBlank(message = "Timezone missing") @Size(max = 64) String timezone,
            @NotNull @Size(max = 40) List<@NotBlank @Size(max = 40) String> equipment,
            @NotEmpty(message = "Pick your training days") Map<String, Integer> schedule,
            @Size(max = 2) String weightUnit) {
    }

    public record ProfileView(
            String username,
            String displayName,
            Double heightCm,
            Double weightKg,
            Integer age,
            Sex sex,
            Experience experience,
            Goal primaryGoal,
            Goal secondaryGoal,
            SplitType split,
            String timezone,
            List<String> equipment,
            Map<String, Integer> schedule,
            boolean onboarded,
            Double bmi,
            Instant createdAt,
            String weightUnit) {
    }
}
