package com.alan.oj.config;

import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import com.aliyun.oss.common.comm.SignVersion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;

@Configuration
@PropertySource(value = "file:${user.home}/.alanoj/oss.properties", ignoreResourceNotFound = true)
public class OssConfig {
    @Bean(destroyMethod = "shutdown")
    @ConditionalOnProperty(prefix = "alanoj.oss", name = {"access-key-id", "access-key-secret", "bucket"})
    public OSS ossClient(@Value("${alanoj.oss.endpoint}") String endpoint,
                         @Value("${alanoj.oss.region}") String region,
                         @Value("${alanoj.oss.access-key-id}") String keyId,
                         @Value("${alanoj.oss.access-key-secret}") String secret) {
        ClientBuilderConfiguration config = new ClientBuilderConfiguration();
        config.setSignatureVersion(SignVersion.V4);
        config.setConnectionTimeout(5000);
        config.setSocketTimeout(15000);
        config.setMaxErrorRetry(1);
        return OSSClientBuilder.create().endpoint(endpoint).region(region)
                .credentialsProvider(new DefaultCredentialProvider(keyId, secret))
                .clientConfiguration(config).build();
    }
}
