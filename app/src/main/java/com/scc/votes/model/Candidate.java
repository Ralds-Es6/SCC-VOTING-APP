package com.scc.votes.model;

public class Candidate {
    public String id;
    public String categoryId;
    public String fullName;
    public String partyTagline;
    public String photoUrl; // Local file path or Supabase Storage HTTPS URL
    public int voteCount;

    public Candidate() {}

    public Candidate(String id, String categoryId, String fullName, String partyTagline) {
        this(id, categoryId, fullName, partyTagline, "");
    }

    public Candidate(String id, String categoryId, String fullName, String partyTagline, String photoUrl) {
        this.id = id;
        this.categoryId = categoryId;
        this.fullName = fullName;
        this.partyTagline = partyTagline;
        this.photoUrl = photoUrl != null ? photoUrl : "";
    }

    public String getInitials() {
        if (fullName == null || fullName.trim().isEmpty()) return "??";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }
}
