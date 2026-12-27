package com.alan.oj;

import com.alan.oj.exception.BusinessException;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.entity.QuestionSubmit;
import com.alan.oj.model.entity.User;
import com.alan.oj.model.vo.QuestionSubmitVO;
import com.alan.oj.service.UserService;
import com.alan.oj.service.impl.QuestionServiceImpl;
import com.alan.oj.service.impl.QuestionSubmitServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SubmissionTest {
    @Test
    void hidesCodeAndDiagnosticsFromOtherUsers() {
        QuestionSubmitServiceImpl service = new QuestionSubmitServiceImpl();
        UserService users = mock(UserService.class);
        ReflectionTestUtils.setField(service, "userService", users);
        QuestionSubmit job = new QuestionSubmit();
        job.setUserId(1L);
        job.setCode("private");
        job.setJudgeInfo("{\"message\":\"Compile Error\",\"detail\":\"line 1\"}");
        User viewer = new User();
        viewer.setId(2L);
        QuestionSubmitVO vo = service.getQuestionSubmitVO(job, viewer);
        assertNull(vo.getCode());
        assertNull(vo.getJudgeInfo().getDetail());
        assertEquals("Compile Error", vo.getJudgeInfo().getMessage());
        when(users.isAdmin(viewer)).thenReturn(true);
        assertEquals("private", service.getQuestionSubmitVO(job, viewer).getCode());
        viewer.setId(1L);
        assertEquals("line 1", service.getQuestionSubmitVO(job, viewer).getJudgeInfo().getDetail());
    }

    @Test
    void enforcesLimitsForEditedFields() {
        QuestionServiceImpl service = new QuestionServiceImpl();
        Question q = new Question();
        q.setJudgeCase("[]");
        assertThrows(BusinessException.class, () -> service.validQuestion(q, false));
        q.setJudgeCase("[{\"input\":\"\",\"output\":\"\"}]");
        q.setJudgeConfig("{\"timeLimit\":5001,\"memoryLimit\":1024}");
        assertThrows(BusinessException.class, () -> service.validQuestion(q, false));
        q.setJudgeConfig("{\"timeLimit\":5000,\"memoryLimit\":262144}");
        service.validQuestion(q, false);
    }
}
