package com.gymguide.profile;

import com.gymguide.catalog.Catalog;
import com.gymguide.common.ApiException;
import com.gymguide.plan.domain.Enums.Sex;
import com.gymguide.plan.domain.Enums.SplitType;
import com.gymguide.plan.engine.ProfileSnapshot;
import com.gymguide.profile.ProfileDtos.ProfileUpdate;
import com.gymguide.profile.ProfileDtos.ProfileView;
import com.gymguide.user.UserAccount;
import com.gymguide.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class ProfileService {

    public static final Set<Integer> SESSION_MINUTES = Set.of(30, 45, 60, 75, 90, 105, 120);
    public static final int MIN_DAYS = 2;
    public static final int MAX_DAYS = 6;

    private final UserRepository users;
    private final Catalog catalog;

    public ProfileService(UserRepository users, Catalog catalog) {
        this.users = users;
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public ProfileView view(UUID userId) {
        return toView(load(userId));
    }

    @Transactional
    public ProfileView update(UUID userId, ProfileUpdate req) {
        UserAccount u = load(userId);
        if (req.secondaryGoal() != null && req.secondaryGoal() == req.primaryGoal()) {
            throw ApiException.badRequest("invalid_goal", "Pick a different secondary goal, or none.");
        }
        try {
            ZoneId.of(req.timezone());
        } catch (DateTimeException e) {
            throw ApiException.badRequest("invalid_timezone", "Unknown timezone.");
        }
        Set<String> equipment = new LinkedHashSet<>();
        for (String id : req.equipment()) {
            if (!catalog.isKnownEquipment(id)) throw ApiException.badRequest("invalid_equipment", "Unknown equipment: " + id);
            equipment.add(id);
        }
        Map<DayOfWeek, Integer> schedule = new TreeMap<>();
        for (var e : req.schedule().entrySet()) {
            DayOfWeek day;
            try {
                day = DayOfWeek.valueOf(e.getKey());
            } catch (IllegalArgumentException ex) {
                throw ApiException.badRequest("invalid_schedule", "Unknown day: " + e.getKey());
            }
            if (e.getValue() == null || !SESSION_MINUTES.contains(e.getValue())) {
                throw ApiException.badRequest("invalid_schedule", "Session length must be 30–120 minutes in 15-minute steps.");
            }
            schedule.put(day, e.getValue());
        }
        if (schedule.size() < MIN_DAYS || schedule.size() > MAX_DAYS) {
            throw ApiException.badRequest("invalid_schedule", "Train 2–6 days a week so at least one day stays a rest day.");
        }

        String name = req.displayName() == null ? null : req.displayName().strip();
        u.setDisplayName(name == null || name.isEmpty() ? null : name);
        u.setHeightCm(round1(req.heightCm()));
        u.setWeightKg(round1(req.weightKg()));
        u.setAge(req.age());
        u.setSex(req.sex().name());
        u.setExperience(req.experience());
        u.setPrimaryGoal(req.primaryGoal());
        u.setSecondaryGoal(req.secondaryGoal());
        u.setSplit(req.split());
        u.setTimezone(req.timezone());
        u.setEquipmentSet(equipment);
        u.setScheduleMap(schedule);
        if (req.weightUnit() != null) u.setWeightUnit(req.weightUnit());
        else if (u.getWeightUnit() == null) u.setWeightUnit("LB");
        u.setOnboarded(true);
        users.save(u);
        return toView(u);
    }

    public static ProfileSnapshot snapshot(UserAccount u) {
        return new ProfileSnapshot(u.getHeightCm(), u.getWeightKg(), u.getAge(), Sex.valueOf(u.getSex()),
                u.getExperience(), u.getPrimaryGoal(), u.getSecondaryGoal(),
                u.getSplit() == null ? SplitType.AUTO : u.getSplit(),
                new TreeMap<>(u.getScheduleMap()), Set.copyOf(u.getEquipmentSet()), u.getPlanSeed());
    }

    private UserAccount load(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.unauthorized("Account not found."));
    }

    private static ProfileView toView(UserAccount u) {
        Map<String, Integer> schedule = new LinkedHashMap<>();
        u.getScheduleMap().forEach((k, v) -> schedule.put(k.name(), v));
        Double bmi = u.getHeightCm() == null || u.getWeightKg() == null ? null
                : Math.round(u.getWeightKg() / Math.pow(u.getHeightCm() / 100.0, 2) * 10) / 10.0;
        return new ProfileView(u.getUsername(), u.getDisplayName(), u.getHeightCm(), u.getWeightKg(), u.getAge(),
                u.getSex() == null ? null : Sex.valueOf(u.getSex()), u.getExperience(), u.getPrimaryGoal(),
                u.getSecondaryGoal(), u.getSplit(), u.getTimezone(), List.copyOf(u.getEquipmentSet()), schedule,
                u.isOnboarded(), bmi, u.getCreatedAt(), u.getWeightUnit());
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
