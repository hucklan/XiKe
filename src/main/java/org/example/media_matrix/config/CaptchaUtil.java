package org.example.media_matrix.config;

import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 图形验证码工具 — 纯内存存储，5 分钟过期，每分钟自动清理。
 */
@Component
public class CaptchaUtil {

    private static final int WIDTH = 140;
    private static final int HEIGHT = 48;
    private static final int TTL_MS = 5 * 60_000; // 5 分钟

    private final Map<String, CaptchaEntry> store = new ConcurrentHashMap<>();

    public CaptchaUtil() {
        // 每 60 秒清理过期验证码
        Thread cleanup = new Thread(() -> {
            while (true) {
                try { Thread.sleep(60_000); } catch (InterruptedException e) { break; }
                long now = System.currentTimeMillis();
                store.entrySet().removeIf(e -> e.getValue().expiresAt < now);
            }
        }, "captcha-cleanup");
        cleanup.setDaemon(true);
        cleanup.start();
    }

    /** 生成验证码，返回 {ticketId, base64Image} */
    public CaptchaResult generate() {
        String code = randomCode(4);
        BufferedImage image = renderImage(code);
        String base64;
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(image, "png", bos);
            base64 = "data:image/png;base64," + Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException("验证码生成失败", e);
        }
        String ticketId = UUID.randomUUID().toString().replace("-", "");
        store.put(ticketId, new CaptchaEntry(code, System.currentTimeMillis() + TTL_MS));
        return new CaptchaResult(ticketId, base64);
    }

    /** 校验验证码，成功后删除（一次性） */
    public boolean validate(String ticketId, String answer) {
        CaptchaEntry entry = store.remove(ticketId);
        if (entry == null || System.currentTimeMillis() > entry.expiresAt) return false;
        return entry.code.equalsIgnoreCase(answer.trim());
    }

    private String randomCode(int len) {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) sb.append(chars.charAt(ThreadLocalRandom.current().nextInt(chars.length())));
        return sb.toString();
    }

    private BufferedImage renderImage(String code) {
        BufferedImage img = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 白色背景
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // 干扰线
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        g.setColor(new Color(200, 200, 220));
        for (int i = 0; i < 6; i++) {
            g.drawLine(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT),
                    rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT));
        }

        // 干扰点
        for (int i = 0; i < 80; i++) {
            g.setColor(new Color(rnd.nextInt(180, 230), rnd.nextInt(180, 230), rnd.nextInt(200, 240)));
            g.fillOval(rnd.nextInt(WIDTH), rnd.nextInt(HEIGHT), 2, 2);
        }

        // 逐字符绘制（旋转+偏移+随机颜色）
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
        return img;
    }

    private record CaptchaEntry(String code, long expiresAt) {}

    public record CaptchaResult(String ticketId, String imageBase64) {}
}
