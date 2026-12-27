package com.alan.oj;

import com.alan.oj.config.OssConfig;
import com.aliyun.oss.OSS;
import com.aliyun.oss.model.CannedAccessControlList;
import com.aliyun.oss.model.OSSObject;
import com.aliyun.oss.model.ObjectMetadata;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Properties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.util.StreamUtils;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "ALANOJ_OSS_TESTS", matches = "true")
class OssIntegrationTest {
    @Test
    void publicAndPrivateObjects() throws Exception {
        Properties p = new Properties();
        try (InputStream input = Files.newInputStream(Paths.get(System.getProperty("user.home"), ".alanoj", "oss.properties"))) {
            p.load(input);
        }
        String endpoint = p.getProperty("alanoj.oss.endpoint");
        String bucket = p.getProperty("alanoj.oss.bucket");
        OSS client = new OssConfig().ossClient(endpoint, p.getProperty("alanoj.oss.region"),
                p.getProperty("alanoj.oss.access-key-id"), p.getProperty("alanoj.oss.access-key-secret"));
        try {
            for (boolean privateRead : new boolean[]{false, true}) {
                String key = "alanoj/test/" + UUID.randomUUID() + ".png";
                byte[] data = Base64.getDecoder().decode(
                        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
                ObjectMetadata meta = new ObjectMetadata();
                meta.setContentType("image/png");
                meta.setContentLength(data.length);
                if (privateRead) {
                    meta.setObjectAcl(CannedAccessControlList.Private);
                }
                client.putObject(bucket, key, new ByteArrayInputStream(data), meta);
                try {
                    try (OSSObject file = client.getObject(bucket, key)) {
                        assertArrayEquals(data, StreamUtils.copyToByteArray(file.getObjectContent()));
                    }
                    URL url = new URL("https://" + bucket + "." + new URL(endpoint).getHost() + "/" + key);
                    HttpURLConnection connection = (HttpURLConnection) url.openConnection();
                    connection.setConnectTimeout(5000);
                    connection.setReadTimeout(10000);
                    try {
                        assertEquals(privateRead ? 403 : 200, connection.getResponseCode());
                    } finally {
                        connection.disconnect();
                    }
                } finally {
                    client.deleteObject(bucket, key);
                }
            }
        } finally {
            client.shutdown();
        }
    }
}
