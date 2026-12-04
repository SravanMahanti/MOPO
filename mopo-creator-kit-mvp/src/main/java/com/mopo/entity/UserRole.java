package com.mopo.entity;

public enum UserRole {
    B2B_USER,  // Studios/Businesses that create and manage campaigns
    B2C_USER,  // Consumers/Fans who browse promotions
    VERIFIED_ACTOR,  // Actor verified by MOPO (manual, admin-only); posts via magic link, no producer login
    ADMIN      // Platform administrators
}
