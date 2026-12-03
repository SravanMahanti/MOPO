package com.mopo.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordPolicyTest {

    @Test
    void acceptsStrongPassword() {
        assertTrue(PasswordPolicy.isValid("Str0ng!Passw0rd"));
        assertTrue(PasswordPolicy.isValid("correct-horse-Battery9!"));
    }

    @Test
    void rejectsNullAndShortPasswords() {
        assertFalse(PasswordPolicy.isValid(null));
        assertFalse(PasswordPolicy.isValid(""));
        assertFalse(PasswordPolicy.isValid("Short1!"));
        assertFalse(PasswordPolicy.isValid("Ab1!Ab1!Ab1")); // 11 chars
    }

    @Test
    void rejectsPasswordMissingOneClass() {
        assertFalse(PasswordPolicy.isValid("alllowercase1!")); // no upper
        assertFalse(PasswordPolicy.isValid("ALLUPPERCASE1!")); // no lower
        assertFalse(PasswordPolicy.isValid("NoDigitsHere!!")); // no digit
        assertFalse(PasswordPolicy.isValid("NoSpecial12345")); // no special
    }

    @Test
    void validateReturnsRequirementsMessage() {
        assertTrue(PasswordPolicy.validate("weak").isPresent());
        assertTrue(PasswordPolicy.validate("weak").get().contains("12 characters"));
        assertTrue(PasswordPolicy.validate("Str0ng!Passw0rd").isEmpty());
    }

    @Test
    void acceptsExactlyTwelveCharsWithAllClasses() {
        assertTrue(PasswordPolicy.isValid("Abcdef1!Ghij"));
    }
}
