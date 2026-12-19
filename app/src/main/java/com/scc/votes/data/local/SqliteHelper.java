package com.scc.votes.data.local;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.User;
import com.scc.votes.model.VoteRecord;
import com.scc.votes.utils.PasswordUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SqliteHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "scc_votes.db";
    private static final int DB_VERSION = 3;

    private static volatile SqliteHelper instance;

    public static SqliteHelper getInstance(Context context) {
        if (instance == null) {
            synchronized (SqliteHelper.class) {
                if (instance == null) {
                    instance = new SqliteHelper(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private SqliteHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE users ("
                + "id TEXT PRIMARY KEY,"
                + "full_name TEXT NOT NULL,"
                + "email TEXT UNIQUE NOT NULL,"
                + "password_hash TEXT NOT NULL,"
                + "role TEXT NOT NULL DEFAULT 'voter',"
                + "auth_provider TEXT NOT NULL DEFAULT 'email'"
                + ")");

        db.execSQL("CREATE TABLE elections ("
                + "id TEXT PRIMARY KEY,"
                + "title TEXT NOT NULL,"
                + "description TEXT NOT NULL DEFAULT '',"
                + "status TEXT NOT NULL DEFAULT 'draft',"
                + "results_released INTEGER NOT NULL DEFAULT 0,"
                + "created_by TEXT,"
                + "created_at INTEGER NOT NULL"
                + ")");

        db.execSQL("CREATE TABLE categories ("
                + "id TEXT PRIMARY KEY,"
                + "election_id TEXT NOT NULL,"
                + "name TEXT NOT NULL,"
                + "sort_order INTEGER NOT NULL DEFAULT 0,"
                + "FOREIGN KEY(election_id) REFERENCES elections(id) ON DELETE CASCADE"
                + ")");

        db.execSQL("CREATE TABLE candidates ("
                + "id TEXT PRIMARY KEY,"
                + "category_id TEXT NOT NULL,"
                + "full_name TEXT NOT NULL,"
                + "party_tagline TEXT NOT NULL DEFAULT 'Independent',"
                + "photo_url TEXT NOT NULL DEFAULT '',"
                + "FOREIGN KEY(category_id) REFERENCES categories(id) ON DELETE CASCADE"
                + ")");

        db.execSQL("CREATE TABLE votes ("
                + "id TEXT PRIMARY KEY,"
                + "election_id TEXT NOT NULL,"
                + "category_id TEXT NOT NULL,"
                + "candidate_id TEXT NOT NULL,"
                + "user_id TEXT NOT NULL,"
                + "cast_at INTEGER NOT NULL,"
                + "is_synced INTEGER NOT NULL DEFAULT 0,"
                + "UNIQUE(election_id, category_id, user_id),"
                + "FOREIGN KEY(election_id) REFERENCES elections(id) ON DELETE CASCADE,"
                + "FOREIGN KEY(category_id) REFERENCES categories(id) ON DELETE CASCADE,"
                + "FOREIGN KEY(candidate_id) REFERENCES candidates(id) ON DELETE CASCADE"
                + ")");

        seedInitialData(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS votes");
        db.execSQL("DROP TABLE IF EXISTS candidates");
        db.execSQL("DROP TABLE IF EXISTS categories");
        db.execSQL("DROP TABLE IF EXISTS elections");
        db.execSQL("DROP TABLE IF EXISTS users");
        onCreate(db);
    }

    private void seedInitialData(SQLiteDatabase db) {
        long now = System.currentTimeMillis();

        // Seed Admin & Voter demo accounts
        insertUserRaw(db, "u-admin-1", "SCC Election Officer", "scc.admin@gmail.com",
                PasswordUtils.sha256("admin1234"), "admin", "email");
        insertUserRaw(db, "u-voter-1", "Gerald Quinto", "gerald.quinto@scc.edu.ph",
                PasswordUtils.sha256("voter1234"), "voter", "email");

        // 1. LIVE Election: SCC Student Council 2026 (results sealed until Admin releases)
        String liveId = "el-scc-2026";
        insertElectionRaw(db, liveId, "SCC Student Council 2026",
                "Annual Student Government General Elections", Election.STATUS_LIVE, false, "u-admin-1", now);

        String catPres = "cat-pres";
        String catVp = "cat-vp";
        String catSec = "cat-sec";
        String catTreas = "cat-treas";

        insertCategoryRaw(db, catPres, liveId, "President", 1);
        insertCategoryRaw(db, catVp, liveId, "Vice President", 2);
        insertCategoryRaw(db, catSec, liveId, "Secretary", 3);
        insertCategoryRaw(db, catTreas, liveId, "Treasurer", 4);

        insertCandidateRaw(db, "cand-am", catPres, "Alyssa Mendoza", "Campus Forward");
        insertCandidateRaw(db, "cand-ml", catPres, "Marco Lim", "Student First");
        insertCandidateRaw(db, "cand-tr", catPres, "Tessa Ramos", "Independent");

        insertCandidateRaw(db, "cand-dc", catVp, "Daniel Cruz", "Campus Forward");
        insertCandidateRaw(db, "cand-sl", catVp, "Sofia Lopez", "Student First");

        insertCandidateRaw(db, "cand-kp", catSec, "Kevin Perez", "Independent");
        insertCandidateRaw(db, "cand-ms", catSec, "Maya Santos", "Campus Forward");

        insertCandidateRaw(db, "cand-bt", catTreas, "Bianca Torres", "Campus Forward");
        insertCandidateRaw(db, "cand-nc", catTreas, "Noah Castillo", "Student First");

        // Seed realistic initial votes from other campus voters so Results look alive
        seedDemoVotes(db, liveId, catPres, "cand-am", 14, now);
        seedDemoVotes(db, liveId, catPres, "cand-ml", 7, now);
        seedDemoVotes(db, liveId, catPres, "cand-tr", 3, now);

        seedDemoVotes(db, liveId, catVp, "cand-dc", 12, now);
        seedDemoVotes(db, liveId, catVp, "cand-sl", 9, now);

        seedDemoVotes(db, liveId, catSec, "cand-kp", 11, now);
        seedDemoVotes(db, liveId, catSec, "cand-ms", 8, now);

        seedDemoVotes(db, liveId, catTreas, "cand-bt", 13, now);
        seedDemoVotes(db, liveId, catTreas, "cand-nc", 6, now);

        // 2. DRAFT Election (Admin can demo Edit & Publish & Delete!)
        String draftId = "el-draft-2026";
        insertElectionRaw(db, draftId, "SCC Sports & Athletics 2026",
                "Draft ballot for Athletics Committee representatives", Election.STATUS_DRAFT, false, "u-admin-1", now - 3600000);
        String catAth = "cat-ath-1";
        insertCategoryRaw(db, catAth, draftId, "Athletics Chair", 1);
        insertCandidateRaw(db, "cand-ath-1", catAth, "Gabriel Navarro", "Green Eagles");
        insertCandidateRaw(db, "cand-ath-2", catAth, "Clarisse Tan", "Independent");

        // 3. CLOSED Election (Official Results Released — Voters can view archived winners)
        String closedId = "el-closed-2025";
        insertElectionRaw(db, closedId, "Student Activities Council 2025",
                "Final archived results from last semester", Election.STATUS_CLOSED, true, "u-admin-1", now - 86400000L * 30);
        String catRep = "cat-rep-1";
        insertCategoryRaw(db, catRep, closedId, "Activities Representative", 1);
        insertCandidateRaw(db, "cand-rep-1", catRep, "Rafael Bautista", "Campus Forward");
        insertCandidateRaw(db, "cand-rep-2", catRep, "Hannah Go", "Student First");
        seedDemoVotes(db, closedId, catRep, "cand-rep-1", 18, now - 86400000L * 30);
        seedDemoVotes(db, closedId, catRep, "cand-rep-2", 11, now - 86400000L * 30);
    }

    private void insertUserRaw(SQLiteDatabase db, String id, String name, String email,
                               String hash, String role, String provider) {
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("full_name", name);
        cv.put("email", email.toLowerCase());
        cv.put("password_hash", hash);
        cv.put("role", role);
        cv.put("auth_provider", provider);
        db.insertWithOnConflict("users", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void insertElectionRaw(SQLiteDatabase db, String id, String title, String desc,
                                   String status, boolean resultsReleased, String createdBy, long createdAt) {
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("title", title);
        cv.put("description", desc);
        cv.put("status", status);
        cv.put("results_released", resultsReleased ? 1 : 0);
        cv.put("created_by", createdBy);
        cv.put("created_at", createdAt);
        db.insertWithOnConflict("elections", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private void insertCategoryRaw(SQLiteDatabase db, String id, String electionId, String name, int order) {
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("election_id", electionId);
        cv.put("name", name);
        cv.put("sort_order", order);
        db.insertWithOnConflict("categories", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private void insertCandidateRaw(SQLiteDatabase db, String id, String categoryId, String fullName, String party) {
        insertCandidateRaw(db, id, categoryId, fullName, party, "");
    }

    private void insertCandidateRaw(SQLiteDatabase db, String id, String categoryId,
                                    String fullName, String party, String photoUrl) {
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("category_id", categoryId);
        cv.put("full_name", fullName);
        cv.put("party_tagline", party);
        cv.put("photo_url", photoUrl != null ? photoUrl : "");
        db.insertWithOnConflict("candidates", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private void seedDemoVotes(SQLiteDatabase db, String electionId, String categoryId,
                               String candidateId, int count, long ts) {
        for (int i = 0; i < count; i++) {
            ContentValues cv = new ContentValues();
            cv.put("id", "seed-" + categoryId + "-" + candidateId + "-" + i);
            cv.put("election_id", electionId);
            cv.put("category_id", categoryId);
            cv.put("candidate_id", candidateId);
            cv.put("user_id", "seed-voter-" + candidateId + "-" + i);
            cv.put("cast_at", ts);
            cv.put("is_synced", 1);
            db.insertWithOnConflict("votes", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    // ==================== USER AUTH OPERATIONS ====================

    public User registerLocalUser(String fullName, String email, String rawPassword, String role) {
        SQLiteDatabase db = getWritableDatabase();
        String normalizedEmail = email.trim().toLowerCase();
        if (findUserByEmail(normalizedEmail) != null) {
            return null;
        }
        String id = UUID.randomUUID().toString();
        insertUserRaw(db, id, fullName.trim(), normalizedEmail,
                PasswordUtils.sha256(rawPassword), role, "email");
        return new User(id, fullName.trim(), normalizedEmail, role, "email");
    }

    public User authenticateLocalUser(String email, String rawPassword) {
        SQLiteDatabase db = getWritableDatabase();
        String normalizedEmail = email.trim().toLowerCase();
        String expectedHash = PasswordUtils.sha256(rawPassword);
        try (Cursor c = db.rawQuery(
                "SELECT id, full_name, email, role, auth_provider FROM users WHERE email=? AND password_hash=?",
                new String[]{normalizedEmail, expectedHash})) {
            if (c.moveToFirst()) {
                return new User(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4));
            }
        }
        // Repair built-in demo accounts if a previous online login overwrote password_hash with OAUTH_VERIFIED
        boolean isDemoAdmin = "scc.admin@gmail.com".equals(normalizedEmail) && "admin1234".equals(rawPassword);
        boolean isDemoVoter = "gerald.quinto@scc.edu.ph".equals(normalizedEmail) && "voter1234".equals(rawPassword);
        if (isDemoAdmin || isDemoVoter) {
            User existing = findUserByEmail(normalizedEmail);
            if (existing != null) {
                return upsertVerifiedEmailUser(existing.id, existing.fullName, normalizedEmail, rawPassword, existing.role);
            }
        }
        return null;
    }

    public User upsertOAuthUser(String id, String fullName, String email, String role, String provider) {
        SQLiteDatabase db = getWritableDatabase();
        String normalizedEmail = email.trim().toLowerCase();
        User existing = findUserByEmail(normalizedEmail);
        String finalRole = existing != null ? existing.role : (role != null ? role : "voter");
        String finalId = (id != null && !id.isEmpty()) ? id : (existing != null ? existing.id : UUID.randomUUID().toString());
        ContentValues cv = new ContentValues();
        cv.put("id", finalId);
        cv.put("full_name", fullName);
        cv.put("email", normalizedEmail);
        cv.put("password_hash", "OAUTH_VERIFIED");
        cv.put("role", finalRole);
        cv.put("auth_provider", provider);
        db.insertWithOnConflict("users", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        return new User(finalId, fullName, normalizedEmail, finalRole, provider);
    }

    public User upsertVerifiedEmailUser(String id, String fullName, String email, String rawPassword, String role) {
        SQLiteDatabase db = getWritableDatabase();
        String normalizedEmail = email.trim().toLowerCase();
        User existing = findUserByEmail(normalizedEmail);
        String finalRole = (role != null && !role.isEmpty()) ? role : (existing != null ? existing.role : "voter");
        String finalId = (id != null && !id.isEmpty()) ? id : (existing != null ? existing.id : UUID.randomUUID().toString());
        ContentValues cv = new ContentValues();
        cv.put("id", finalId);
        cv.put("full_name", fullName);
        cv.put("email", normalizedEmail);
        cv.put("password_hash", PasswordUtils.sha256(rawPassword));
        cv.put("role", finalRole);
        cv.put("auth_provider", "email");
        db.insertWithOnConflict("users", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        return new User(finalId, fullName, normalizedEmail, finalRole, "email");
    }

    public User findUserByEmail(String email) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, full_name, email, role, auth_provider FROM users WHERE email=?",
                new String[]{email.trim().toLowerCase()})) {
            if (c.moveToFirst()) {
                return new User(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4));
            }
        }
        return null;
    }

    // ==================== ELECTION CRUD OPERATIONS ====================

    public List<Election> getAllElections(boolean includeDrafts) {
        SQLiteDatabase db = getReadableDatabase();
        List<Election> list = new ArrayList<>();
        String query = includeDrafts
                ? "SELECT id, title, description, status, results_released, created_by, created_at FROM elections ORDER BY created_at DESC"
                : "SELECT id, title, description, status, results_released, created_by, created_at FROM elections WHERE status IN ('live','closed') ORDER BY CASE status WHEN 'live' THEN 0 ELSE 1 END, created_at DESC";

        try (Cursor c = db.rawQuery(query, null)) {
            while (c.moveToNext()) {
                Election e = new Election(
                        c.getString(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getInt(4) == 1, c.getString(5), c.getLong(6));
                populateElectionDetails(db, e);
                list.add(e);
            }
        }
        return list;
    }

    public Election getElectionById(String electionId) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, title, description, status, results_released, created_by, created_at FROM elections WHERE id=?",
                new String[]{electionId})) {
            if (c.moveToFirst()) {
                Election e = new Election(
                        c.getString(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getInt(4) == 1, c.getString(5), c.getLong(6));
                populateElectionDetails(db, e);
                return e;
            }
        }
        return null;
    }

    private void populateElectionDetails(SQLiteDatabase db, Election election) {
        Map<String, Integer> voteCountByCandidate = new HashMap<>();
        try (Cursor vc = db.rawQuery(
                "SELECT candidate_id, COUNT(*) FROM votes WHERE election_id=? GROUP BY candidate_id",
                new String[]{election.id})) {
            while (vc.moveToNext()) {
                voteCountByCandidate.put(vc.getString(0), vc.getInt(1));
            }
        }

        try (Cursor uc = db.rawQuery(
                "SELECT COUNT(DISTINCT user_id) FROM votes WHERE election_id=?",
                new String[]{election.id})) {
            if (uc.moveToFirst()) {
                election.totalVotes = uc.getInt(0);
            }
        }

        election.categories.clear();
        try (Cursor cc = db.rawQuery(
                "SELECT id, election_id, name, sort_order FROM categories WHERE election_id=? ORDER BY sort_order ASC",
                new String[]{election.id})) {
            while (cc.moveToNext()) {
                PositionCategory cat = new PositionCategory(
                        cc.getString(0), cc.getString(1), cc.getString(2), cc.getInt(3));
                int catVotes = 0;
                try (Cursor candC = db.rawQuery(
                        "SELECT id, category_id, full_name, party_tagline, photo_url FROM candidates WHERE category_id=?",
                        new String[]{cat.id})) {
                    while (candC.moveToNext()) {
                        Candidate cand = new Candidate(
                                candC.getString(0), candC.getString(1), candC.getString(2),
                                candC.getString(3), candC.getString(4));
                        Integer cnt = voteCountByCandidate.get(cand.id);
                        cand.voteCount = cnt != null ? cnt : 0;
                        catVotes += cand.voteCount;
                        cat.candidates.add(cand);
                    }
                }
                cat.totalVotes = catVotes;
                election.categories.add(cat);
            }
        }
    }

    /**
     * Creates a new election or updates an existing DRAFT election.
     * Enforces Integrity Rule: Live/Closed elections cannot be edited.
     */
    public boolean saveDraftElection(Election election) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (election.id == null || election.id.isEmpty()) {
                election.id = UUID.randomUUID().toString();
            } else {
                Election existing = getElectionById(election.id);
                if (existing != null && !existing.isDraft()) {
                    return false; // Integrity Rule: locked once published
                }
            }
            if (election.createdAt == 0) {
                election.createdAt = System.currentTimeMillis();
            }

            ContentValues ecv = new ContentValues();
            ecv.put("id", election.id);
            ecv.put("title", election.title.trim());
            ecv.put("description", election.description != null ? election.description.trim() : "");
            ecv.put("status", election.status != null ? election.status : Election.STATUS_DRAFT);
            ecv.put("results_released", election.resultsReleased ? 1 : 0);
            ecv.put("created_by", election.createdBy);
            ecv.put("created_at", election.createdAt);
            db.insertWithOnConflict("elections", null, ecv, SQLiteDatabase.CONFLICT_REPLACE);

            // Replace categories & candidates cleanly (safe because election is Draft)
            db.delete("categories", "election_id=?", new String[]{election.id});
            int order = 1;
            for (PositionCategory cat : election.categories) {
                if (cat.id == null || cat.id.isEmpty()) {
                    cat.id = UUID.randomUUID().toString();
                }
                cat.electionId = election.id;
                cat.sortOrder = order++;
                insertCategoryRaw(db, cat.id, election.id, cat.name.trim(), cat.sortOrder);
                for (Candidate cand : cat.candidates) {
                    if (cand.id == null || cand.id.isEmpty()) {
                        cand.id = UUID.randomUUID().toString();
                    }
                    cand.categoryId = cat.id;
                    String party = (cand.partyTagline == null || cand.partyTagline.trim().isEmpty())
                            ? "Independent" : cand.partyTagline.trim();
                    insertCandidateRaw(db, cand.id, cat.id, cand.fullName.trim(), party, cand.photoUrl);
                }
            }

            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    public boolean updateElectionStatus(String electionId, String newStatus) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", newStatus);
        return db.update("elections", cv, "id=?", new String[]{electionId}) > 0;
    }

    public boolean releaseOfficialResults(String electionId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", Election.STATUS_CLOSED);
        cv.put("results_released", 1);
        return db.update("elections", cv, "id=?", new String[]{electionId}) > 0;
    }

    public boolean deleteElection(String electionId) {
        SQLiteDatabase db = getWritableDatabase();
        return db.delete("elections", "id=?", new String[]{electionId}) > 0;
    }

    // ==================== VOTING & OFFLINE SYNC QUEUE ====================

    public Map<String, String> getUserVotesForElection(String electionId, String userId) {
        SQLiteDatabase db = getReadableDatabase();
        Map<String, String> map = new LinkedHashMap<>();
        try (Cursor c = db.rawQuery(
                "SELECT category_id, candidate_id FROM votes WHERE election_id=? AND user_id=?",
                new String[]{electionId, userId})) {
            while (c.moveToNext()) {
                map.put(c.getString(0), c.getString(1));
            }
        }
        return map;
    }

    public List<VoteRecord> castBallotLocal(String electionId, String userId,
                                            Map<String, String> categoryToCandidate, boolean markSynced) {
        SQLiteDatabase db = getWritableDatabase();
        List<VoteRecord> inserted = new ArrayList<>();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            for (Map.Entry<String, String> entry : categoryToCandidate.entrySet()) {
                String voteId = UUID.randomUUID().toString();
                ContentValues cv = new ContentValues();
                cv.put("id", voteId);
                cv.put("election_id", electionId);
                cv.put("category_id", entry.getKey());
                cv.put("candidate_id", entry.getValue());
                cv.put("user_id", userId);
                cv.put("cast_at", now);
                cv.put("is_synced", markSynced ? 1 : 0);
                long rowId = db.insertWithOnConflict("votes", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                if (rowId != -1) {
                    inserted.add(new VoteRecord(voteId, electionId, entry.getKey(),
                            entry.getValue(), userId, now, markSynced));
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return inserted;
    }

    public List<VoteRecord> getPendingUnsyncedVotes() {
        SQLiteDatabase db = getReadableDatabase();
        List<VoteRecord> pending = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "SELECT id, election_id, category_id, candidate_id, user_id, cast_at, is_synced FROM votes WHERE is_synced=0",
                null)) {
            while (c.moveToNext()) {
                pending.add(new VoteRecord(
                        c.getString(0), c.getString(1), c.getString(2),
                        c.getString(3), c.getString(4), c.getLong(5), c.getInt(6) == 1));
            }
        }
        return pending;
    }

    public int getPendingUnsyncedVoteCount() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM votes WHERE is_synced=0", null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public int getUserCastElectionCount(String userId) {
        if (userId == null) return 0;
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT COUNT(DISTINCT election_id) FROM votes WHERE user_id=?",
                new String[]{userId})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public void markVoteSynced(String voteId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_synced", 1);
        db.update("votes", cv, "id=?", new String[]{voteId});
    }

    /**
     * Merges a live Supabase cloud snapshot into local SQLite while preserving
     * ALL local votes (both unsynced and previously cast) so a voter's ballot
     * can never be wiped or re-voted after submission.
     */
    public void mergeCloudSnapshot(List<Election> remoteElections, List<VoteRecord> remoteVotes) {
        if (remoteElections == null) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            // Backup ALL existing local votes before refreshing elections (avoids ON DELETE CASCADE wipe)
            List<VoteRecord> localVotesBackup = new ArrayList<>();
            try (Cursor vc = db.rawQuery(
                    "SELECT id, election_id, category_id, candidate_id, user_id, cast_at, is_synced FROM votes", null)) {
                while (vc.moveToNext()) {
                    localVotesBackup.add(new VoteRecord(
                            vc.getString(0), vc.getString(1), vc.getString(2),
                            vc.getString(3), vc.getString(4), vc.getLong(5), vc.getInt(6) == 1));
                }
            }

            // Refresh elections/categories/candidates with authoritative cloud state
            db.delete("elections", null, null);
            for (Election e : remoteElections) {
                insertElectionRaw(db, e.id, e.title, e.description, e.status,
                        e.resultsReleased, e.createdBy, e.createdAt);
                for (PositionCategory cat : e.categories) {
                    insertCategoryRaw(db, cat.id, e.id, cat.name, cat.sortOrder);
                    for (Candidate cand : cat.candidates) {
                        insertCandidateRaw(db, cand.id, cat.id, cand.fullName, cand.partyTagline, cand.photoUrl);
                    }
                }
            }

            // 1. Insert authoritative cloud votes
            if (remoteVotes != null) {
                for (VoteRecord v : remoteVotes) {
                    ContentValues cv = new ContentValues();
                    cv.put("id", v.id);
                    cv.put("election_id", v.electionId);
                    cv.put("category_id", v.categoryId);
                    cv.put("candidate_id", v.candidateId);
                    cv.put("user_id", v.userId);
                    cv.put("cast_at", v.castAt);
                    cv.put("is_synced", 1);
                    db.insertWithOnConflict("votes", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                }
            }

            // 2. Restore any local votes (especially unsynced offline votes) safely
            for (VoteRecord v : localVotesBackup) {
                if (!v.isSynced) {
                    ContentValues cv = new ContentValues();
                    cv.put("id", v.id);
                    cv.put("election_id", v.electionId);
                    cv.put("category_id", v.categoryId);
                    cv.put("candidate_id", v.candidateId);
                    cv.put("user_id", v.userId);
                    cv.put("cast_at", v.castAt);
                    cv.put("is_synced", 0);
                    db.insertWithOnConflict("votes", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
                }
            }

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
