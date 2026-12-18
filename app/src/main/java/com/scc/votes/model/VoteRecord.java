package com.scc.votes.model;

public class VoteRecord {
    public String id;
    public String electionId;
    public String categoryId;
    public String candidateId;
    public String userId;
    public long castAt;
    public boolean isSynced;

    public VoteRecord() {}

    public VoteRecord(String id, String electionId, String categoryId, String candidateId,
                      String userId, long castAt, boolean isSynced) {
        this.id = id;
        this.electionId = electionId;
        this.categoryId = categoryId;
        this.candidateId = candidateId;
        this.userId = userId;
        this.castAt = castAt;
        this.isSynced = isSynced;
    }
}
