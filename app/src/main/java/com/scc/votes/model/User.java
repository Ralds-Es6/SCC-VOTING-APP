package com.scc.votes.model;

public class User {
    public String id;
    public String fullName;
    public String email;
    public String role; // "voter" or "admin"
    public String authProvider; // "email" or "google"

    public User() {}

    public User(String id, String fullName, String email, String role, String authProvider) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.role = role;
        this.authProvider = authProvider;
    }

    public boolean isAdmin() {
        return "admin".equalsIgnoreCase(role);
    }

    public String getInitials() {
        if (fullName == null || fullName.trim().isEmpty()) return "SC";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }
}
