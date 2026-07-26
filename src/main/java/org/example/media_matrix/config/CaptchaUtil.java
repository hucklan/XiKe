package org.example.media_matrix.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Component
public class CaptchaUtil {

    private static final int WIDTH = 140;
    private static final int HEIGHT = 48;
    private static final int TTL_MINUTES = 5;
    private static final String KEY_PREFIX = "captcha:";

    @Autowired
    private StringRedisTemplate redis;

    public CaptchaResult generate() {
        String code = randomCode(4);
        String ticketId = UUID.randomUUID().toString().replace("-", "");
        String base64 = renderBase64(code);

        redis.opsForValue().set(KEY_PREFIX + ticketId, code, TTL_MINUTES, TimeUnit.MINUTES);
        return new CaptchaResult(ticketId, base64);
    }

    public boolean validate(String ticketId, String answer) {
        if (ticketId == null || answer == null) return false;
        String key = KEY_PREFIX + ticketId;
        String stored = redis.opsForValue().getAndDelete(key);
        return stored != null && stored.equalsIgnoreCase(answer.trim());
    }

    private String renderBase64(String code) {
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, WIDTH, HEIGHT);

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        g.setColor(new Color(200, 200, 220));
        for (int i = 0; i < 6; i++)
            g.drawLine(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT), rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT));
        for (int i = 0; i < 80; i++) {
            g.setColor(new Color(rnd.nextInt(180, 230), rnd.nextInt(180, 230), rnd.nextInt(200, 240)));
            g.fillOval(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT), 2, 2);
        }

        int x = 10;
        for (char c : code.toCharArray()) {
            g.setFont(new Font("Arial", Font.BOLD, 28 + rnd.nextInt(6)));
            g.setColor(new Color(rnd.nextInt(30, 120), rnd.nextInt(30, 100), rnd.nextInt(100, 180)));
            double angle = Math.toRadians(rnd.nextInt(-15, 15));
            g.rotate(angle, x + 14, 30);
            g.drawString(String.valueOf(c), x, 34);
            g.rotate(-angle, x + 14, 30);
            x += 30 + rnd.nextInt(4);
        }
        g.dispose();

        try (ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", bos);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException("验证码生成失败", e);
        }
    }

    private String randomCode(int len) {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++)
            sb.append(chars.charAt(ThreadLocalRandom.current().nextInt(chars.length())));
        return sb.toString();
    }

    public record CaptchaResult(String ticketId, String imageBase64) {}
}
