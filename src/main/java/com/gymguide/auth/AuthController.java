package com.gymguide.auth;

import com.gymguide.auth.AuthDtos.AuthResponse;
import com.gymguide.auth.AuthDtos.LoginRequest;
import com.gymguide.auth.AuthDtos.QuestionOption;
import com.gymguide.auth.AuthDtos.QuestionResponse;
import com.gymguide.auth.AuthDtos.RecoveryQuestionRequest;
import com.gymguide.auth.AuthDtos.RecoveryResetRequest;
import com.gymguide.auth.AuthDtos.RegisterRequest;
import com.gymguide.user.SecurityQuestion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/questions")
    public List<QuestionOption> questions() {
        return Arrays.stream(SecurityQuestion.values()).map(q -> new QuestionOption(q.name(), q.text)).toList();
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        return auth.register(req, http.getRemoteAddr());
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        return auth.login(req, http.getRemoteAddr());
    }

    @PostMapping("/recovery/question")
    public QuestionResponse question(@Valid @RequestBody RecoveryQuestionRequest req, HttpServletRequest http) {
        return new QuestionResponse(auth.recoveryQuestion(req.username(), http.getRemoteAddr()));
    }

    @PostMapping("/recovery/reset")
    public AuthResponse reset(@Valid @RequestBody RecoveryResetRequest req, HttpServletRequest http) {
        return auth.resetPassword(req, http.getRemoteAddr());
    }
}
