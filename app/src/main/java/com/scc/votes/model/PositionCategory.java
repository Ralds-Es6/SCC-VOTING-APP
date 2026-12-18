package com.scc.votes.model;

import java.util.ArrayList;
import java.util.List;

public class PositionCategory {
    public String id;
    public String electionId;
    public String name;
    public int sortOrder;
    public int totalVotes;
    public List<Candidate> candidates = new ArrayList<>();

    public PositionCategory() {}

    public PositionCategory(String id, String electionId, String name, int sortOrder) {
        this.id = id;
        this.electionId = electionId;
        this.name = name;
        this.sortOrder = sortOrder;
    }
}
