package com.alan.oj.service;

import com.alan.oj.common.ErrorCode;
import com.alan.oj.exception.BusinessException;
import com.alan.oj.exception.ThrowUtils;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSException;
import com.aliyun.oss.model.CannedAccessControlList;
import com.aliyun.oss.model.OSSObject;
import com.aliyun.oss.model.ObjectMetadata;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StreamUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@Slf4j
public class ImageStorage {
    private static final String UUID_IMAGE = "[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}\\.(?:png|jpg)";

    private final ObjectProvider<OSS> clients;
    private final String bucket;
    private final String publicBase;

    public ImageStorage(ObjectProvider<OSS> clients, @Value("${alanoj.oss.bucket:}") String bucket,
                        @Value("${alanoj.oss.endpoint:}") String endpoint) {
        this.clients = clients;
        this.bucket = bucket;
        if (StringUtils.isAnyBlank(bucket, endpoint)) {
            this.publicBase = null;
        } else {
            String host = URI.create(endpoint).getHost();
            this.publicBase = host == null ? null : "https://" + bucket + "." + host + "/";
        }
    }

    public String upload(String biz, long owner, MultipartFile file) {
        boolean avatar = "avatar".equals(biz);
        boolean answer = "answer".equals(biz);
        ThrowUtils.throwIf(!avatar && !answer && !"question".equals(biz), ErrorCode.PARAMS_ERROR, "上传用途无效");
        int limit = (avatar ? 2 : 5) * 1024 * 1024;
        ThrowUtils.throwIf(file == null || file.isEmpty() || file.getSize() > limit, ErrorCode.PARAMS_ERROR,
                avatar ? "请选择不超过 2 MB 的头像" : "请选择不超过 5 MB 的图片");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        String format = validateAndEncode(file, buffer);
        ThrowUtils.throwIf(buffer.size() > limit, ErrorCode.PARAMS_ERROR, "图片处理后体积过大，请压缩后上传");
        String name = UUID.randomUUID() + ("png".equals(format) ? ".png" : ".jpg");
        String key = "alanoj/" + biz + "/" + owner + "/" + name;
        ObjectMetadata meta = new ObjectMetadata();
        meta.setContentLength(buffer.size());
        meta.setContentType("image/" + format);
        meta.setContentDisposition("inline");
        if (answer) {
            // 与对象一起写入私有权限，不允许先公开后改 ACL。
            meta.setObjectAcl(CannedAccessControlList.Private);
        }
        OSS client = client();
        ThrowUtils.throwIf(!answer && publicBase == null, ErrorCode.OPERATION_ERROR, "未配置图片存储服务");
        try {
            client.putObject(bucket, key, new ByteArrayInputStream(buffer.toByteArray()), meta);
        } catch (RuntimeException e) {
            throw unavailable(e);
        }
        return answer ? "/api/file/answer/" + owner + "/" + name : publicBase + key;
    }

    public boolean isOwnAvatar(String url, long userId) {
        if (publicBase == null || url == null) {
            return false;
        }
        String prefix = publicBase + "alanoj/avatar/" + userId + "/";
        return url.startsWith(prefix) && validName(url.substring(prefix.length()));
    }

    public String extractAvatarKey(String url, long userId) {
        return isOwnAvatar(url, userId) ? url.substring(publicBase.length()) : null;
    }

    public Set<String> extractQuestionImageKeys(long owner, String... texts) {
        Set<String> keys = new LinkedHashSet<>();
        if (owner < 1 || texts == null) {
            return keys;
        }
        Pattern questionPattern = publicBase == null ? null
                : Pattern.compile(Pattern.quote(publicBase + "alanoj/question/" + owner + "/")
                        + "(" + UUID_IMAGE + ")(?![A-Za-z0-9_.-])");
        Pattern answerPattern = Pattern.compile(Pattern.quote("/api/file/answer/" + owner + "/")
                + "(" + UUID_IMAGE + ")(?![A-Za-z0-9_.-])");
        for (String text : texts) {
            if (StringUtils.isBlank(text)) {
                continue;
            }
            if (questionPattern != null) {
                Matcher matcher = questionPattern.matcher(text);
                while (matcher.find()) {
                    keys.add("alanoj/question/" + owner + "/" + matcher.group(1));
                }
            }
            Matcher matcher = answerPattern.matcher(text);
            while (matcher.find()) {
                keys.add("alanoj/answer/" + owner + "/" + matcher.group(1));
            }
        }
        return keys;
    }

    public void deleteAfterCommit(String key) {
        if (StringUtils.isNotBlank(key)) {
            deleteAfterCommit(Collections.singleton(key));
        }
    }

    public void deleteAfterCommit(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        Set<String> targets = new LinkedHashSet<>();
        for (String key : keys) {
            if (StringUtils.isNotBlank(key) && key.startsWith("alanoj/")) {
                targets.add(key);
            }
        }
        if (targets.isEmpty() || clients.getIfAvailable() == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteKeysQuietly(targets);
                }
            });
        } else {
            deleteKeysQuietly(targets);
        }
    }

    private void deleteKeysQuietly(Collection<String> keys) {
        OSS client = clients.getIfAvailable();
        if (client == null) {
            return;
        }
        for (String key : keys) {
            try {
                client.deleteObject(bucket, key);
            } catch (RuntimeException e) {
                log.warn("清理 OSS 图片失败 key={} err={}", key, e instanceof OSSException
                        ? ((OSSException) e).getErrorCode() : e.getClass().getSimpleName());
            }
        }
    }

    public byte[] readAnswer(long owner, String name) {
        ThrowUtils.throwIf(owner < 1 || !validName(name), ErrorCode.PARAMS_ERROR);
        OSS client = client();
        try (OSSObject object = client.getObject(bucket, "alanoj/answer/" + owner + "/" + name)) {
            return StreamUtils.copyToByteArray(object.getObjectContent());
        } catch (OSSException e) {
            if ("NoSuchKey".equals(e.getErrorCode())) {
                throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
            }
            throw unavailable(e);
        } catch (IOException | RuntimeException e) {
            throw unavailable(e);
        }
    }

    private boolean validName(String name) {
        return name.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}\\.(png|jpg)");
    }

    private OSS client() {
        OSS client = clients.getIfAvailable();
        ThrowUtils.throwIf(client == null, ErrorCode.OPERATION_ERROR, "未配置图片存储服务");
        return client;
    }

    private BusinessException unavailable(Exception e) {
        log.warn("图片存储操作失败 {}", e instanceof OSSException
                ? ((OSSException) e).getErrorCode() : e.getClass().getSimpleName());
        return new BusinessException(ErrorCode.OPERATION_ERROR, "图片存储暂不可用，请稍后重试");
    }

    // 先读取真实格式和尺寸再解码。重新编码去掉照片定位信息、附加文件和原始文件名。
    private String validateAndEncode(MultipartFile file, ByteArrayOutputStream output) {
        try (InputStream in = file.getInputStream();
             MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(in)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException();
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!"png".equals(format) && !"jpeg".equals(format)) {
                    throw new IOException();
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                ThrowUtils.throwIf(width > 8192 || height > 8192 || (long) width * height > 16000000,
                        ErrorCode.PARAMS_ERROR, "图片最长边不能超过 8192 像素，总像素不能超过 1600 万");
                BufferedImage image = reader.read(0);
                if (!ImageIO.write(image, format, output)) {
                    throw new IOException();
                }
                return format;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请上传有效的 PNG 或 JPEG 图片");
        }
    }
}
