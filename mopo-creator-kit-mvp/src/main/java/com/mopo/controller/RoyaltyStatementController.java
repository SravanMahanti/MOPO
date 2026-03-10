package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@Controller
@RequestMapping("/b2b/valuation/royalty")
public class RoyaltyStatementController {

    @Autowired
    private UserRepository userRepository;

    /**
     * Upload royalty statement PDF
     * Note: This is a basic structure - OCR processing will be added later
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

        // TODO: Implement PDF processing and OCR
        // For now, just return success
        return new UploadResponse(true, "File uploaded successfully. Processing will begin shortly.", 
                file.getOriginalFilename());
    }

    public static class UploadResponse {
        private boolean success;
        private String message;
        private String filename;

        public UploadResponse(boolean success, String message, String filename) {
            this.success = success;
            this.message = message;
            this.filename = filename;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public String getFilename() { return filename; }
    }
}

