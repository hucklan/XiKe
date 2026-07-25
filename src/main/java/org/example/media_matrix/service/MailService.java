package org.example.media_matrix.service;

import jakarta.mail.internet.InternetAddress;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class MailService {

    @Autowired
    private JavaMailSender mailSender;

    public void sendVerificationCode(String to, String code) {
        SimpleMailMessage msg = new SimpleMailMessage();
        try {
            msg.setFrom(String.valueOf(new InternetAddress("1535588524@qq.com", "析客")));
        } catch (Exception e) {
            msg.setFrom("1535588524@qq.com");
        }
        msg.setTo(to);
        msg.setSubject("析客 Xike — 邮箱验证码");
        msg.setText(String.format("""
                您的验证码是：%s

                验证码 10 分钟内有效，请勿泄露给他人。

                析客 Xike · 智能AI文档提取平台
                """, code));
        mailSender.send(msg);
        log.info("验证码已发送至 {}", to);
    }
}
