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
import java.util.Iterator;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@Slf4j
public class ImageStorage {
    private final ObjectProvider<OSS> clients;
    private final String bucket;
    private final String publicBase;

    public ImageStorage(ObjectProvider<OSS> clients, @Value("${alanoj.oss.bucket:}") String bucket,
                        @Value("${alanoj.oss.endpoint:}") String endpoint) {
        this.clients = clients;
        this.bucket = bucket;
        this.publicBase = "https://" + bucket + "." + URI.create(endpoint).getHost() + "/";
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
        try {
            client.putObject(bucket, key, new ByteArrayInputStream(buffer.toByteArray()), meta);
        } catch (RuntimeException e) {
            throw unavailable(e);
        }
        return answer ? "/api/file/answer/" + owner + "/" + name : publicBase + key;
    }

    public boolean isOwnAvatar(String url, long userId) {
        String prefix = publicBase + "alanoj/avatar/" + userId + "/";
        return url.startsWith(prefix) && validName(url.substring(prefix.length()));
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
