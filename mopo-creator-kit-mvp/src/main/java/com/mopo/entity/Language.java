package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** V45 language, PK is the ISO code (e.g. 'te'). */
@Entity
@Table(name = "language")
public class Language {
    @Id @Column(length = 10) private String code;
    @Column(length = 100) private String name;
    @Column(name = "created_at") private LocalDateTime createdAt;
    public Language() {}
    public Language(String code, String name) { this.code = code; this.name = name; this.createdAt = LocalDateTime.now(); }
    public String getCode() { return code; } public void setCode(String v) { code = v; }
    public String getName() { return name; } public void setName(String v) { name = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
}
