package com.mopo.controller;

import com.mopo.entity.RoyaltyStatement;
import com.mopo.entity.User;
import com.mopo.repository.RoyaltyStatementRepository;
import com.mopo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/b2b/valuation/royalty")
public class RoyaltyStatementController {

    private static final Logger log = LoggerFactory.getLogger(RoyaltyStatementController.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoyaltyStatementRepository royaltyStatementRepository;

    @Value("${file.upload.dir:uploads/royalty/}")
    private String uploadDir;

    /**
     * Upload royalty statement PDF
     * Stores the file and creates a RoyaltyStatement record with PENDING status
     */
    @PostMapping("/upload")
    @ResponseBody
    public UploadResponse uploadStatement(
            Authentication authentication,
            @RequestParam("file") MultipartFile file,
            @RequestParam String platform) {

        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return new UploadResponse(false, "User not found", null);
        }

        if (file.isEmpty()) {
            return new UploadResponse(false, "File is empty", null);
        }

        if (!file.getContentType().contains("pdf") && !file.getOriginalFilename().endsWith(".pdf")) {
            return new UploadResponse(false, "Only PDF files are accepted", null);
        }

        try {
            // Create upload directory if it doesn't exist
            Path uploadPath = Paths.get(uploadDir);
            Files.createDirectories(uploadPath);

            // Generate unique filename
            String filename = UUID.randomUUID().toString() + "_" + file.getOriginalFilename();
            Path filePath = uploadPath.resolve(filename);

            // Save file
            Files.write(filePath, file.getBytes());

            // Create RoyaltyStatement record
            RoyaltyStatement statement = new RoyaltyStatement();
            statement.setUser(user);
            statement.setPlatform(platform);
            statement.setPdfUrl(filePath.toString());
            statement.setStatus("PENDING");
            statement.setCreatedAt(LocalDateTime.now());

            RoyaltyStatement saved = royaltyStatementRepository.save(statement);

            log.info("Royalty statement uploaded for user {} from platform {}", user.getId(), platform);

            return new UploadResponse(true,
                    "File uploaded successfully. OCR processing will begin shortly.",
                    file.getOriginalFilename(),
                    saved.getId());
        } catch (IOException e) {
            log.error("Failed to save royalty statement file", e);
            return new UploadResponse(false, "Failed to save file: " + e.getMessage(), null);
        }
    }

    /**
     * List royalty statements for the current user
     */
    @GetMapping("/list")
    @ResponseBody
    public List<RoyaltyStatement> listStatements(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return List.of();
        }
        return royaltyStatementRepository.findByUserOrderByCreatedAtDesc(user);
    }

    /**
     * Get a specific royalty statement
     */
    @GetMapping("/{id}")
    @ResponseBody
    public RoyaltyStatement getStatement(
            @PathVariable Long id,
            Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return null;
        }

        return royaltyStatementRepository.findById(id)
                .filter(s -> s.getUser().getId().equals(user.getId()))
                .orElse(null);
    }

    public static class UploadResponse {
        private boolean success;
        private String message;
        private String filename;
        private Long statementId;

        public UploadResponse(boolean success, String message, String filename) {
            this(success, message, filename, null);
        }

        public UploadResponse(boolean success, String message, String filename, Long statementId) {
            this.success = success;
            this.message = message;
            this.filename = filename;
            this.statementId = statementId;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public String getFilename() { return filename; }
        public Long getStatementId() { return statementId; }
    }
}

