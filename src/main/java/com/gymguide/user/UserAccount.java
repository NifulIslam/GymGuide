package com.gymguide.user;

import com.gymguide.crypto.EncryptedConverters;
import com.gymguide.plan.domain.Enums.Experience;
import com.gymguide.plan.domain.Enums.Goal;
import com.gymguide.plan.domain.Enums.SplitType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "security_question", nullable = false, length = 40)
    private SecurityQuestion securityQuestion;

    @Column(name = "security_answer_hash", nullable = false, length = 100)
    private String securityAnswerHash;

    @Column(name = "recovery_code_hash", nullable = false, length = 100)
    private String recoveryCodeHash;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Column(name = "failed_logins", nullable = false)
    private int failedLogins;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "failed_recoveries", nullable = false)
    private int failedRecoveries;

    @Column(name = "recovery_locked_until")
    private Instant recoveryLockedUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Convert(converter = EncryptedConverters.StringConverter.class)
    @Column(name = "display_name", length = 512)
    private String displayName;

    @Convert(converter = EncryptedConverters.DoubleConverter.class)
    @Column(name = "height_cm")
    private Double heightCm;

    @Convert(converter = EncryptedConverters.DoubleConverter.class)
    @Column(name = "weight_kg")
    private Double weightKg;

    @Convert(converter = EncryptedConverters.IntegerConverter.class)
    @Column(name = "age")
    private Integer age;

    @Convert(converter = EncryptedConverters.StringConverter.class)
    @Column(name = "sex")
    private String sex;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Experience experience;

    @Enumerated(EnumType.STRING)
    @Column(name = "primary_goal", length = 20)
    private Goal primaryGoal;

    @Enumerated(EnumType.STRING)
    @Column(name = "secondary_goal", length = 20)
    private Goal secondaryGoal;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private SplitType split;

    @Column(length = 64)
    private String timezone;

    @Column(length = 1000)
    private String equipment;

    @Column(length = 200)
    private String schedule;

    @Column(name = "plan_seed", nullable = false)
    private int planSeed;

    @Column(nullable = false)
    private boolean onboarded;

    @Column(name = "weight_unit", nullable = false, length = 2)
    private String weightUnit = "LB";

    protected UserAccount() {
    }

    public UserAccount(String username, String passwordHash, SecurityQuestion question,
                       String answerHash, String recoveryCodeHash) {
        this.id = UUID.randomUUID();
        this.username = username;
        this.passwordHash = passwordHash;
        this.securityQuestion = question;
        this.securityAnswerHash = answerHash;
        this.recoveryCodeHash = recoveryCodeHash;
        this.createdAt = Instant.now();
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public boolean isRecoveryLocked(Instant now) {
        return recoveryLockedUntil != null && recoveryLockedUntil.isAfter(now);
    }

    public void registerFailedLogin(Instant now, int maxAttempts, java.time.Duration lockFor) {
        failedLogins++;
        if (failedLogins >= maxAttempts) {
            lockedUntil = now.plus(lockFor);
            failedLogins = 0;
        }
    }

    public void registerFailedRecovery(Instant now, int maxAttempts, java.time.Duration lockFor) {
        failedRecoveries++;
        if (failedRecoveries >= maxAttempts) {
            recoveryLockedUntil = now.plus(lockFor);
            failedRecoveries = 0;
        }
    }

    public void clearLoginFailures() {
        failedLogins = 0;
        lockedUntil = null;
    }

    public void clearRecoveryFailures() {
        failedRecoveries = 0;
        recoveryLockedUntil = null;
    }

    public void changePassword(String newHash) {
        this.passwordHash = newHash;
        this.tokenVersion++;
        clearLoginFailures();
    }

    public void revokeTokens() {
        this.tokenVersion++;
    }

    public Map<DayOfWeek, Integer> getScheduleMap() {
        Map<DayOfWeek, Integer> map = new TreeMap<>();
        if (schedule == null || schedule.isBlank()) return map;
        for (String part : schedule.split(",")) {
            String[] kv = part.split(":");
            map.put(DayOfWeek.valueOf(kv[0]), Integer.parseInt(kv[1]));
        }
        return map;
    }

    public void setScheduleMap(Map<DayOfWeek, Integer> map) {
        this.schedule = new TreeMap<>(map).entrySet().stream()
                .map(e -> e.getKey().name() + ":" + e.getValue())
                .collect(Collectors.joining(","));
    }

    public Set<String> getEquipmentSet() {
        if (equipment == null || equipment.isBlank()) return new LinkedHashSet<>();
        return Arrays.stream(equipment.split(",")).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public void setEquipmentSet(Set<String> ids) {
        this.equipment = ids.stream().sorted().collect(Collectors.joining(","));
    }

    public UUID getId() { return id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public SecurityQuestion getSecurityQuestion() { return securityQuestion; }
    public String getSecurityAnswerHash() { return securityAnswerHash; }
    public String getRecoveryCodeHash() { return recoveryCodeHash; }
    public int getTokenVersion() { return tokenVersion; }
    public Instant getLockedUntil() { return lockedUntil; }
    public Instant getRecoveryLockedUntil() { return recoveryLockedUntil; }
    public Instant getCreatedAt() { return createdAt; }
    public String getDisplayName() { return displayName; }
    public Double getHeightCm() { return heightCm; }
    public Double getWeightKg() { return weightKg; }
    public Integer getAge() { return age; }
    public String getSex() { return sex; }
    public Experience getExperience() { return experience; }
    public Goal getPrimaryGoal() { return primaryGoal; }
    public Goal getSecondaryGoal() { return secondaryGoal; }
    public SplitType getSplit() { return split; }
    public String getTimezone() { return timezone; }
    public int getPlanSeed() { return planSeed; }
    public boolean isOnboarded() { return onboarded; }
    public String getWeightUnit() { return weightUnit == null ? "LB" : weightUnit; }

    public void setSecurity(SecurityQuestion q, String answerHash) {
        this.securityQuestion = q;
        this.securityAnswerHash = answerHash;
    }

    public void setRecoveryCodeHash(String hash) { this.recoveryCodeHash = hash; }
    public void setDisplayName(String v) { this.displayName = v; }
    public void setHeightCm(Double v) { this.heightCm = v; }
    public void setWeightKg(Double v) { this.weightKg = v; }
    public void setAge(Integer v) { this.age = v; }
    public void setSex(String v) { this.sex = v; }
    public void setExperience(Experience v) { this.experience = v; }
    public void setPrimaryGoal(Goal v) { this.primaryGoal = v; }
    public void setSecondaryGoal(Goal v) { this.secondaryGoal = v; }
    public void setSplit(SplitType v) { this.split = v; }
    public void setTimezone(String v) { this.timezone = v; }
    public void bumpPlanSeed() { this.planSeed++; }
    public void setOnboarded(boolean v) { this.onboarded = v; }
    public void setWeightUnit(String v) { this.weightUnit = "KG".equalsIgnoreCase(v) ? "KG" : "LB"; }
}
