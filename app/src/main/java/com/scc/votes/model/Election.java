package com.scc.votes.model;

import java.util.ArrayList;
import java.util.List;

public class Election {
    public static final String STATUS_DRAFT = "draft";
    public static final String STATUS_LIVE = "live";
    public static final String STATUS_CLOSED = "closed";

    public String id;
    public String title;
    public String description;
    public String status; // "draft", "live", "closed"
    public boolean resultsReleased; // Strict compliance: voters only see tally when true
    public String createdBy;
    public long createdAt;
    public int totalVotes;
    public List<PositionCategory> categories = new ArrayList<>();

    public Election() {}

    public Election(String id, String title, String description, String status,
                    boolean resultsReleased, String createdBy, long createdAt) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.status = status;
        this.resultsReleased = resultsReleased;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public boolean isDraft() {
        return STATUS_DRAFT.equalsIgnoreCase(status);
    }

    public boolean isLive() {
        return STATUS_LIVE.equalsIgnoreCase(status);
    }

    public boolean isClosed() {
        return STATUS_CLOSED.equalsIgnoreCase(status);
    }
}
