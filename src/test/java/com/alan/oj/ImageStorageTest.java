package com.alan.oj;

import com.alan.oj.controller.FileController;
import com.alan.oj.exception.BusinessException;
import com.alan.oj.model.entity.Question;
import com.alan.oj.model.entity.User;
import com.alan.oj.service.ImageStorage;
import com.alan.oj.service.QuestionService;
import com.alan.oj.service.UserService;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.ObjectMetadata;
import java.io.InputStream;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;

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
}
