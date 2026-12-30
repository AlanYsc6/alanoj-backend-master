package com.alan.oj;

import com.alan.oj.common.DeleteRequest;
import com.alan.oj.controller.FileController;
import com.alan.oj.controller.QuestionController;
import com.alan.oj.controller.UserController;
import com.alan.oj.exception.BusinessException;
import com.alan.oj.model.dto.question.QuestionEditRequest;
import com.alan.oj.model.dto.question.QuestionUpdateRequest;
import com.alan.oj.model.dto.user.UserUpdateMyRequest;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.entity.User;
import com.alan.oj.service.ImageStorage;
import com.alan.oj.service.QuestionService;
import com.alan.oj.service.QuestionSubmitService;
import com.alan.oj.service.UserService;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.ObjectMetadata;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ImageStorageTest {
    private final OSS oss = mock(OSS.class);
    private final UserService users = mock(UserService.class);
    private final QuestionService questions = mock(QuestionService.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockMultipartFile image = png(Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="));
    private final ImageStorage storage;

    ImageStorageTest() {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("client", oss);
        storage = new ImageStorage(beans.getBeanProvider(OSS.class), "sample", "https://oss.example.org");
    }

    private MockMultipartFile png(byte[] bytes) {
        return new MockMultipartFile("file", "photo.png", "image/png", bytes);
    }

    @Test
    void rejectsInvalidInputBeforeAccessingStorage() {
        assertThrows(BusinessException.class, () -> storage.upload("unknown", 2, image));
        assertThrows(BusinessException.class, () -> storage.upload("avatar", 2, png(new byte[]{1, 2})));
        assertThrows(BusinessException.class, () -> storage.upload("avatar", 2, png(new byte[2097153])));
        assertThrows(BusinessException.class, () -> storage.readAnswer(2, "../3/photo.png"));
        verifyNoInteractions(oss);
    }

    @Test
    void avatarUsesOwnPublicPath() {
        String url = storage.upload("avatar", 2, image);
        assertTrue(url.startsWith("https://sample.oss.example.org/alanoj/avatar/2/"));
        assertTrue(storage.isOwnAvatar(url, 2));
        assertFalse(storage.isOwnAvatar(url, 3));
        assertFalse(storage.isOwnAvatar(url + "?external", 2));
    }

    @Test
    void privateAclIsSetInTheInitialWrite() {
        String url = storage.upload("answer", 2, image);
        assertTrue(url.startsWith("/api/file/answer/2/"));
        ArgumentCaptor<ObjectMetadata> metadata = ArgumentCaptor.forClass(ObjectMetadata.class);
        verify(oss).putObject(eq("sample"), eq(url.replace("/api/file/", "alanoj/")),
                any(InputStream.class), metadata.capture());
        assertEquals("private", metadata.getValue().getRawMetadata().get("x-oss-object-acl").toString());
    }

    @Test
    void rejectsGuestAndOtherUserBeforeReadingAnswer() {
        FileController files = new FileController(storage, users, questions);
        String name = "01234567-0123-0123-0123-0123456789ab.png";
        assertEquals(403, files.answerImage(2, name, request).getStatusCodeValue());
        User reader = new User();
        reader.setId(3L);
        when(users.getLoginUserPermitNull(request)).thenReturn(reader);
        assertEquals(403, files.answerImage(2, name, request).getStatusCodeValue());
        verifyNoInteractions(oss);
    }

    @Test
    void onlyAdminCanUploadForAnotherAuthorAndAuthorRetainsAccess() {
        FileController files = new FileController(storage, users, questions);
        Question question = new Question();
        question.setUserId(2L);
        when(questions.getById(7L)).thenReturn(question);
        User editor = new User();
        editor.setId(3L);
        when(users.getLoginUser(request)).thenReturn(editor);
        assertThrows(BusinessException.class, () -> files.upload(image, "answer", 7L, request));
        verifyNoInteractions(oss);
        when(users.isAdmin(editor)).thenReturn(true);
        assertTrue(files.upload(image, "answer", 7L, request).getData().startsWith("/api/file/answer/2/"));
    }

    @Test
    void extractsOwnAvatarKeyOnly() {
        String uuid = "01234567-0123-0123-0123-0123456789ab.png";
        String ownUrl = "https://sample.oss.example.org/alanoj/avatar/2/" + uuid;
        String otherUrl = "https://sample.oss.example.org/alanoj/avatar/3/" + uuid;
        assertEquals("alanoj/avatar/2/" + uuid, storage.extractAvatarKey(ownUrl, 2));
        assertNull(storage.extractAvatarKey(otherUrl, 2));
        assertNull(storage.extractAvatarKey("https://external.example.org/" + uuid, 2));
        assertNull(storage.extractAvatarKey(ownUrl + "?v=1", 2));
        assertNull(storage.extractAvatarKey(null, 2));
    }

    @Test
    void extractsOnlyOwnerQuestionAndAnswerImageKeys() {
        String u1 = "01234567-0123-0123-0123-0123456789ab.png";
        String u2 = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.jpg";
        String u3 = "11111111-2222-3333-4444-555555555555.png";
        String text1 = "![q](https://sample.oss.example.org/alanoj/question/2/" + u1 + ") "
                + "![dup](https://sample.oss.example.org/alanoj/question/2/" + u1 + ") "
                + "![otherQ](https://sample.oss.example.org/alanoj/question/3/" + u3 + ") "
                + "![badExt](https://sample.oss.example.org/alanoj/question/2/" + u3 + ".bak)";
        String text2 = "![a](/api/file/answer/2/" + u2 + ") "
                + "![otherA](/api/file/answer/3/" + u3 + ") "
                + "![ext](https://external.example.org/alanoj/question/2/" + u3 + ") "
                + "![badAns](/api/file/answer/2/" + u3 + ".bak)";
        Set<String> expected = new HashSet<>(Arrays.asList(
                "alanoj/question/2/" + u1,
                "alanoj/answer/2/" + u2
        ));
        assertEquals(expected, storage.extractQuestionImageKeys(2, text1, text2, null, ""));
        assertTrue(storage.extractQuestionImageKeys(0, text1, text2).isEmpty());
    }

    @Test
    void deletesImmediatelyOutsideTransactionAndSwallowsErrors() {
        String k1 = "alanoj/question/2/01234567-0123-0123-0123-0123456789ab.png";
        String k2 = "alanoj/answer/2/aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.jpg";
        doThrow(new RuntimeException("boom")).when(oss).deleteObject("sample", k1);
        assertDoesNotThrow(() -> storage.deleteAfterCommit(Arrays.asList(k1, "other/prefix.png", k2, k2)));
        verify(oss).deleteObject("sample", k1);
        verify(oss).deleteObject("sample", k2);
        verifyNoMoreInteractions(oss);
    }

    @Test
    void deletesOnlyAfterTransactionCommit() {
        String key = "alanoj/avatar/2/01234567-0123-0123-0123-0123456789ab.png";
        TransactionSynchronizationManager.initSynchronization();
        try {
            storage.deleteAfterCommit(key);
            verifyNoInteractions(oss);
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
            verify(oss, times(1)).deleteObject("sample", key);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        reset(oss);
        TransactionSynchronizationManager.initSynchronization();
        try {
            storage.deleteAfterCommit(key);
            verifyNoInteractions(oss);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verifyNoInteractions(oss);
    }

    @Test
    void handlesUnconfiguredOssSafely() {
        DefaultListableBeanFactory emptyBeans = new DefaultListableBeanFactory();
        ImageStorage unconfigured = new ImageStorage(emptyBeans.getBeanProvider(OSS.class), "", "");
        String url = "https://sample.oss.example.org/alanoj/avatar/2/01234567-0123-0123-0123-0123456789ab.png";
        assertFalse(unconfigured.isOwnAvatar(url, 2));
        assertNull(unconfigured.extractAvatarKey(url, 2));
        assertTrue(unconfigured.extractQuestionImageKeys(2, "![q](" + url + ")").isEmpty());
        assertDoesNotThrow(() -> unconfigured.deleteAfterCommit("alanoj/avatar/2/test.png"));
    }

    @Test
    void cleansUpOldAvatarAndQuestionImagesInControllers() {
        String oldUuid = "01234567-0123-0123-0123-0123456789ab.png";
        String newUuid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.jpg";
        String oldAvatar = "https://sample.oss.example.org/alanoj/avatar/2/" + oldUuid;
        String newAvatar = "https://sample.oss.example.org/alanoj/avatar/2/" + newUuid;

        User loginUser = new User();
        loginUser.setId(2L);
        loginUser.setUserAvatar(oldAvatar);
        when(users.getLoginUser(request)).thenReturn(loginUser);
        when(users.updateById(any(User.class))).thenReturn(true);

        UserController userController = new UserController();
        ReflectionTestUtils.setField(userController, "userService", users);
        ReflectionTestUtils.setField(userController, "images", storage);

        // 仅改昵称（userAvatar == null）不删除旧头像
        UserUpdateMyRequest nameOnly = new UserUpdateMyRequest();
        nameOnly.setUserName("Alice");
        userController.updateMyUser(nameOnly, request);
        verifyNoInteractions(oss);

        // 头像未变化不删除旧头像
        UserUpdateMyRequest sameAvatar = new UserUpdateMyRequest();
        sameAvatar.setUserAvatar(oldAvatar);
        userController.updateMyUser(sameAvatar, request);
        verifyNoInteractions(oss);

        // 更换头像删除旧头像
        UserUpdateMyRequest replaceAvatar = new UserUpdateMyRequest();
        replaceAvatar.setUserAvatar(newAvatar);
        userController.updateMyUser(replaceAvatar, request);
        verify(oss, times(1)).deleteObject("sample", "alanoj/avatar/2/" + oldUuid);

        // 移除头像删除旧头像
        reset(oss);
        UserUpdateMyRequest removeAvatar = new UserUpdateMyRequest();
        removeAvatar.setUserAvatar("");
        userController.updateMyUser(removeAvatar, request);
        verify(oss, times(1)).deleteObject("sample", "alanoj/avatar/2/" + oldUuid);

        // 题目删除与编辑清理
        reset(oss);
        QuestionSubmitService submits = mock(QuestionSubmitService.class);
        QuestionController questionController = new QuestionController();
        ReflectionTestUtils.setField(questionController, "questionService", questions);
        ReflectionTestUtils.setField(questionController, "questionSubmitService", submits);
        ReflectionTestUtils.setField(questionController, "userService", users);
        ReflectionTestUtils.setField(questionController, "images", storage);

        String keepKey = "alanoj/question/2/" + oldUuid;
        String dropKey = "alanoj/answer/2/" + newUuid;
        Question oldQuestion = new Question();
        oldQuestion.setId(9L);
        oldQuestion.setUserId(2L);
        oldQuestion.setContent("![keep](https://sample.oss.example.org/" + keepKey + ")");
        oldQuestion.setAnswer("![drop](/api/file/answer/2/" + newUuid + ")");
        when(questions.getById(9L)).thenReturn(oldQuestion);
        when(questions.updateById(any(Question.class))).thenReturn(true);
        when(questions.removeById(9L)).thenReturn(true);

        // 编辑时仅传 title（content/answer 为 null）不误删图片
        QuestionEditRequest titleOnly = new QuestionEditRequest();
        titleOnly.setId(9L);
        titleOnly.setTitle("New Title");
        questionController.editQuestion(titleOnly, request);
        verifyNoInteractions(oss);

        // 编辑时移除 answer 中的图片，保留 content 中的图片
        QuestionEditRequest editReq = new QuestionEditRequest();
        editReq.setId(9L);
        editReq.setContent(oldQuestion.getContent());
        editReq.setAnswer("no images");
        questionController.editQuestion(editReq, request);
        verify(oss, times(1)).deleteObject("sample", dropKey);
        verify(oss, never()).deleteObject("sample", keepKey);

        // 管理员更新移除 content 中的图片
        reset(oss);
        QuestionUpdateRequest updateReq = new QuestionUpdateRequest();
        updateReq.setId(9L);
        updateReq.setContent("removed");
        updateReq.setAnswer(oldQuestion.getAnswer());
        questionController.updateQuestion(updateReq);
        verify(oss, times(1)).deleteObject("sample", keepKey);
        verify(oss, never()).deleteObject("sample", dropKey);

        // 删除题目清理全部归属该题主的题图和题解图
        reset(oss);
        DeleteRequest deleteReq = new DeleteRequest();
        deleteReq.setId(9L);
        questionController.deleteQuestion(deleteReq, request);
        verify(oss, times(1)).deleteObject("sample", keepKey);
        verify(oss, times(1)).deleteObject("sample", dropKey);
        assertEquals(Collections.emptySet(), storage.extractQuestionImageKeys(2, ""));
    }
}
