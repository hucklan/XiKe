package org.example.media_matrix.controller;

import org.example.media_matrix.common.Result;
import org.example.media_matrix.config.CaptchaUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class CaptchaController {

    @Autowired private CaptchaUtil captchaUtil;

    /** 获取图形验证码 */
    @GetMapping("/captcha")
    public Result<CaptchaUtil.CaptchaResult> getCaptcha() {
        return Result.success(captchaUtil.generate());
    }

    /** 校验图形验证码（供前端预校验或后端内部调用） */
    @PostMapping("/verify-captcha")
    public Result<Boolean> verifyCaptcha(@RequestBody Map<String, String> body) {
        boolean ok = captchaUtil.validate(body.get("ticketId"), body.get("answer"));
        return ok ? Result.success(true) : Result.error(400, "验证码错误或已过期");
    }
}
