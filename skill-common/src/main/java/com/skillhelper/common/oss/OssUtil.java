package com.skillhelper.common.oss;

import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSException;
import com.aliyun.oss.model.PutObjectRequest;
import com.skillhelper.common.exception.BizException;
import com.skillhelper.common.result.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * @author FY
 * @version 1.0
 * Copyright © 2026 All Rights Reserved.
 * @create 2026-10-21 09:42
 * @project skill-helper
 * @fileName OssUtil.java
 */
/**
 * OSS 上传/删除工具（公共模块版）。
 *
 * 由 skill-user 的 OssUtil 抽出来，多了一个 dir 参数：
 *   skill-user 传 "avatar"        → avatar/xxx.png
 *   skill-service 传 "skill/cover" → skill/cover/xxx.png
 * 这样各业务模块都不必自己再写一套 OSS 客户端和签名逻辑。
 *
 * 不是 @Component：由 OssAutoConfiguration 注册成 Bean，
 * 只有在配置了 aliyun.oss.* 的服务里才会存在（未配置的服务不受影响）。
 */
@Slf4j
public class OssUtil {

    /** 只允许图片后缀：这个工具最终会暴露给用户上传，不加白名单等于开放任意文件上传 */
    private static final Set<String> ALLOWED_SUFFIX = Set.of("jpg", "jpeg", "png", "webp", "gif", "bmp");

    private static final long MAX_SIZE = 5L * 1024 * 1024;

    private final OSS ossClient;
    private final OssProperties properties;

    public OssUtil(OSS ossClient, OssProperties properties) {
        this.ossClient = ossClient;
        this.properties = properties;
    }

    /**
     * 上传图片到 OSS。
     *
     * @param file 上传的图片
     * @param dir  OSS 上的目录，如 "avatar"、"skill/cover"（不要以 / 开头结尾）
     * @return 图片完整访问 url
     */
    public String upload(MultipartFile file, String dir) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "上传文件不能为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "图片不能超过 5MB");
        }

        // 原始文件名可能为 null（走流式上传时），后缀一律小写处理
        String originalFilename = file.getOriginalFilename();
        String suffix = "";
        if (originalFilename != null && originalFilename.lastIndexOf('.') > -1) {
            suffix = originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        }
        // 取不到后缀就直接拒绝，避免拼出 "avatar/uuid." 这种空后缀对象名
        if (!ALLOWED_SUFFIX.contains(suffix)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "只支持 " + String.join("/", ALLOWED_SUFFIX) + " 格式的图片");
        }

        String prefix = (dir == null || dir.isBlank()) ? "" : dir.replaceAll("^/+|/+$", "") + "/";
        // 拼接路径 dir/UUID.后缀，UUID 去掉横线，避免生成带 - 的对象名
        String objectName = prefix + UUID.randomUUID().toString().replace("-", "") + "." + suffix;

        try {
            ossClient.putObject(new PutObjectRequest(properties.getBucketName(), objectName, file.getInputStream()));
        } catch (IOException e) {
            log.error("上传 OSS 失败: objectName={}", objectName, e);
            throw new BizException(ResultCode.FAIL.getCode(), "图片上传失败，请稍后重试");
        } catch (OSSException e) {
            // OSS 服务端明确拒绝（最常见是 accessKey 拼错/被禁用/没有该 bucket 权限）。
            // 单独区分出来：这属于配置问题，报「图片上传失败」会让人以为是网络抖动，查半天代码。
            log.error("OSS 拒绝上传请求: errorCode={}, requestId={}, message={}",
                    e.getErrorCode(), e.getRequestId(), e.getErrorMessage());
            throw new BizException(ResultCode.FAIL.getCode(),
                    "OSS 拒绝上传(" + e.getErrorCode() + ")，请检查 aliyun.oss 的 accessKey 配置");
        }
        return buildUrl(objectName);
    }

    /**
     * 删除 OSS 上的旧文件（换头像/换封面时清理，避免桶里堆垃圾）。
     *
     * 只删本桶前缀下的地址：库里存的可能是历史外链，直接按 substring 拼 objectName
     * 会删错对象甚至抛异常。
     */
    public void deleteFile(String fileUrl) {
        if (fileUrl == null || fileUrl.isBlank()) {
            return;
        }
        String prefix = bucketPrefix();
        if (!fileUrl.startsWith(prefix)) {
            return;
        }
        String objectName = fileUrl.substring(prefix.length());
        if (objectName.isBlank()) {
            return;
        }
        try {
            ossClient.deleteObject(properties.getBucketName(), objectName);
        } catch (Exception e) {
            // 删旧图失败不能影响主流程（新图已经传上去了），只记日志
            log.warn("删除 OSS 旧文件失败: objectName={}, err={}", objectName, e.getMessage());
        }
    }

    /** 拼对象名的公网访问地址 */
    public String buildUrl(String objectName) {
        return bucketPrefix() + objectName;
    }

    private String bucketPrefix() {
        return "https://" + properties.getBucketName() + "." + properties.getEndpoint() + "/";
    }
}
