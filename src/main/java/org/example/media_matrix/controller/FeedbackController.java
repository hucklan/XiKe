package org.example.media_matrix.controller;

import org.example.media_matrix.common.Result;
import org.example.media_matrix.entity.Feedback;
import org.example.media_matrix.mapper.FeedbackMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/feedback")
public class FeedbackController {

    @Autowired private FeedbackMapper feedbackMapper;

    @PostMapping
    public Result<String> submit(@RequestBody Map<String, String> body,
                                  @RequestAttribute(value = "userId", required = false) Long userId) {
        String content = body.get("content");
        if (content == null || content.trim().isBlank()) {
            return Result.error(400, "反馈内容不能为空");
        }
        String contact = body.get("contact");

        Feedback fb = new Feedback();
        fb.setUserId(userId);
        fb.setContent(content.trim());
        fb.setContact(contact != null ? contact.trim() : null);
        fb.setCreatedAt(new Date());
        feedbackMapper.insert(fb);

        return Result.success("感谢反馈！我们会认真对待每一条建议。");
    }
}
