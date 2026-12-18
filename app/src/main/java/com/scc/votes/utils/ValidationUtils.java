package com.scc.votes.utils;

import android.util.Patterns;

public final class ValidationUtils {
    private ValidationUtils() {}

    public static String validateFullName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "Full name is required.";
        }
        if (name.trim().length() < 2) {
            return "Enter at least 2 characters.";
        }
        return null;
    }

    public static String validateEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            return "Email address is required.";
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            return "Enter a valid email address.";
        }
        return null;
    }

    public static String validatePassword(String password) {
        if (password == null || password.isEmpty()) {
            return "Password is required.";
        }
        if (password.length() < 8) {
            return "Use at least 8 characters.";
        }
        return null;
    }

    public static String validateConfirmPassword(String password, String confirmPassword) {
        if (confirmPassword == null || confirmPassword.isEmpty()) {
            return "Please confirm your password.";
        }
        if (!confirmPassword.equals(password)) {
            return "Passwords don't match.";
        }
        return null;
    }

    public static String validateRequiredText(String value, String fieldLabel) {
        if (value == null || value.trim().isEmpty()) {
            return fieldLabel + " is required.";
        }
        return null;
    }
}
