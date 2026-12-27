package com.alan.oj.controller;

import com.alan.oj.common.BaseResponse;
import com.alan.oj.common.ErrorCode;
import com.alan.oj.common.ResultUtils;
import com.alan.oj.exception.ThrowUtils;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.entity.User;
import com.alan.oj.service.ImageStorage;
import com.alan.oj.service.QuestionService;
import com.alan.oj.service.UserService;
import javax.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/file")
@RequiredArgsConstructor
public class FileController {
    private final ImageStorage images;
    private final UserService users;
    private final QuestionService questions;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BaseResponse<String> upload(@RequestPart("file") MultipartFile file, @RequestParam String biz,
                                      @RequestParam(required = false) Long questionId, HttpServletRequest request) {
        User user = users.getLoginUser(request);
        long owner = user.getId();
        if (questionId != null && !"avatar".equals(biz)) {
            Question question = questions.getById(questionId);
            ThrowUtils.throwIf(question == null, ErrorCode.NOT_FOUND_ERROR);
            ThrowUtils.throwIf(!question.getUserId().equals(user.getId()) && !users.isAdmin(user), ErrorCode.NO_AUTH_ERROR);
            // 管理员编辑他人题目时，原题主仍需能读取题解配图。
            owner = question.getUserId();
        }
        return ResultUtils.success(images.upload(biz, owner, file));
    }

    @GetMapping("/answer/{owner}/{name:.+}")
    public ResponseEntity<byte[]> answerImage(@PathVariable long owner, @PathVariable String name,
                                              HttpServletRequest request) {
        User user = users.getLoginUserPermitNull(request);
        if (user == null || (user.getId() != owner && !users.isAdmin(user))) {
            return ResponseEntity.status(403).cacheControl(CacheControl.noStore()).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .contentType(name.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                .body(images.readAnswer(owner, name));
    }
}
