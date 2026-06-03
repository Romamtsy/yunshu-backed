package com.cool.core.publics.aliyun;

import com.aliyun.oss.HttpMethod;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.model.PutObjectRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.net.URL;
import java.time.LocalDate;
import java.util.Date;
import java.util.UUID;

@Component
public class AliyunOssUtil {

    private static String endpoint;
    private static String accessKeyId;
    private static String accessKeySecret;
    private static String bucketName;

    @Value("${aliyun.oss.endpoint}")
    public void setEndpoint(String endpoint) {
        AliyunOssUtil.endpoint = endpoint;
    }

    @Value("${aliyun.oss.accessKeyId}")
    public void setAccessKeyId(String accessKeyId) {
        AliyunOssUtil.accessKeyId = accessKeyId;
    }

    @Value("${aliyun.oss.accessKeySecret}")
    public void setAccessKeySecret(String accessKeySecret) {
        AliyunOssUtil.accessKeySecret = accessKeySecret;
    }

    @Value("${aliyun.oss.bucketName}")
    public void setBucketName(String bucketName) {
        AliyunOssUtil.bucketName = bucketName;
    }

    /**
     * ⭐ 上传到私有 OSS 并返回 Signed URL
     */
    public static String uploadAndGetSignedUrl(
            InputStream inputStream,
            String suffix,
            int expireSeconds
    ) {

        String objectKey = "vl-temp/"
                + LocalDate.now()
                + "/"
                + UUID.randomUUID()
                + suffix;

        OSS ossClient = new OSSClientBuilder()
                .build(endpoint, accessKeyId, accessKeySecret);

        try {
            ossClient.putObject(bucketName, objectKey, inputStream);

            Date expiration = new Date(System.currentTimeMillis() + expireSeconds * 1000L);

            URL signedUrl = ossClient.generatePresignedUrl(
                    bucketName,
                    objectKey,
                    expiration,
                    HttpMethod.GET
            );

            return signedUrl.toString();

        } finally {
            ossClient.shutdown();
        }
    }
}
