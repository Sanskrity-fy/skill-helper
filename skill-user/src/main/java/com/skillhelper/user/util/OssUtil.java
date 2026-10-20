package com.skillhelper.user.util;

import com.aliyun.oss.OSS;
import com.aliyun.oss.model.PutObjectRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-15 11:38
 * @project skill-helper
 * @fileName OssUtil.java
 */
@Component
@RequiredArgsConstructor
public class OssUtil {

    private final OSS ossClient;
    private final com.skillhelper.user.config.OssConfig ossConfig;

    /**
     * 上传头像
     * @param file 头像文件
     * @return 图片完整访问url
     */
    public String uploadAvatar(MultipartFile file){
        if(file.isEmpty()){
            throw new RuntimeException("文件不能为空");
        }
        // 获取原始后缀
        String originalFilename = file.getOriginalFilename();
        String suffix = originalFilename.substring(originalFilename.lastIndexOf("."));
        // 拼接路径 avatar/UUID.png
        String objectName = "avatar/" + UUID.randomUUID().toString().replace("-","") + suffix;

        try {
            PutObjectRequest putObjectRequest = new PutObjectRequest(ossConfig.getBucketName(), objectName, file.getInputStream());
            ossClient.putObject(putObjectRequest);
            // 拼接访问地址
            String url = "https://" + ossConfig.getBucketName() + "." + ossConfig.getEndpoint() + "/" + objectName;
            return url;
        } catch (IOException e) {
            throw new RuntimeException("头像上传OSS失败", e);
        }
    }

    /**
     * 删除OSS旧头像（修改用户头像时调用，清理旧图片）
     */
    public void deleteFile(String fileUrl){
        // 1. 空值直接返回
        if(fileUrl == null || fileUrl.isBlank()){
            return;
        }
        String prefix = "https://" + ossConfig.getBucketName() + "." + ossConfig.getEndpoint() + "/";
        // 2. 判断：必须以OSS前缀开头，否则不执行删除
        if(!fileUrl.startsWith(prefix)){
            return;
        }
        String objectName = fileUrl.substring(prefix.length());
        ossClient.deleteObject(ossConfig.getBucketName(), objectName);
    }
}