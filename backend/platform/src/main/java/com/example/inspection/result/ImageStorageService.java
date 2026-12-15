package com.example.inspection.result;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.inspection.common.BusinessException;
import com.example.inspection.common.ErrorCodes;
import com.example.inspection.common.enums.ResultStatus;
import com.example.inspection.gateway.dto.ImageUploadResponse;
import com.example.inspection.result.entity.InspectionImage;
import com.example.inspection.result.mapper.InspectionImageMapper;
import com.example.inspection.robot.entity.Robot;
import com.example.inspection.task.entity.InspectionTask;
import com.example.inspection.task.entity.TaskResult;
import com.example.inspection.task.mapper.InspectionTaskMapper;
import com.example.inspection.task.mapper.TaskResultMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ImageStorageService {

    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    private static final DateTimeFormatter FOLDER_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final InspectionTaskMapper taskMapper;
    private final TaskResultMapper resultMapper;
    private final InspectionImageMapper imageMapper;

    @Value("${app.image.dir:./data/images}")
    private String imageDir;

    @Value("${app.image.url-prefix:/files/images}")
    private String imageUrlPrefix;

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(root());
        } catch (IOException e) {
            throw new IllegalStateException("无法创建图片目录: " + root(), e);
        }
    }

    @Transactional
    public ImageUploadResponse save(Robot robot, Long taskId, Long seq, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("图片不能为空");
        }
        String contentType = file.getContentType();
        String extension;
        if ("image/png".equalsIgnoreCase(contentType)) {
            extension = "png";
        } else if ("image/jpeg".equalsIgnoreCase(contentType)) {
            extension = "jpg";
        } else {
            throw BusinessException.badRequest("仅支持 PNG/JPEG 图片");
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw BusinessException.badRequest("图片大小不能超过 5MB");
        }
        InspectionTask task = taskMapper.selectById(taskId);
        if (task == null || !task.getRobotId().equals(robot.getId())) {
            throw BusinessException.notFound("任务不存在");
        }
        TaskResult result = resultMapper.selectOne(new LambdaQueryWrapper<TaskResult>()
                .eq(TaskResult::getTaskId, taskId).eq(TaskResult::getSeq, seq));
        if (result == null) {
            throw BusinessException.notFound("任务点位不存在");
        }
        if (!ResultStatus.RUNNING.name().equals(result.getStatus())
                && !ResultStatus.DONE.name().equals(result.getStatus())) {
            throw BusinessException.conflict("结果行当前状态不允许上传图片");
        }
        if (result.getCaptureImage() == null || result.getCaptureImage() != 1) {
            throw BusinessException.conflict("该点位未配置拍照");
        }

        LocalDateTime now = LocalDateTime.now();
        String folder = now.format(FOLDER_FORMAT);
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        String relativePath = folder + "/" + fileName;
        Path target = root().resolve(relativePath).normalize();
        try {
            Files.createDirectories(target.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Failed to store image for task={} seq={}", taskId, seq, e);
            throw new BusinessException(500, ErrorCodes.INTERNAL_ERROR, "图片保存失败");
        }
        InspectionImage image = new InspectionImage();
        image.setResultId(result.getId());
        image.setFilePath(relativePath);
        image.setContentType(contentType.toLowerCase());
        image.setFileSize((int) file.getSize());
        image.setCapturedAt(now);
        imageMapper.insert(image);
        return new ImageUploadResponse(image.getId(), url(relativePath), now);
    }

    public Path root() {
        return Paths.get(imageDir).toAbsolutePath().normalize();
    }

    private String url(String filePath) {
        String prefix = imageUrlPrefix == null ? "/files/images" : imageUrlPrefix;
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return prefix + "/" + filePath;
    }
}
