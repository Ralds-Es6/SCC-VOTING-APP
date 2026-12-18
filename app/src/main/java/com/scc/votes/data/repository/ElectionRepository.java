package com.scc.votes.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.scc.votes.data.local.SqliteHelper;
import com.scc.votes.data.remote.SupabaseClient;
import com.scc.votes.model.Election;
import com.scc.votes.model.VoteRecord;
import com.scc.votes.utils.NetworkUtils;
import com.scc.votes.utils.SessionManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ElectionRepository {
    public interface SyncCallback {
        void onComplete(boolean syncedCloud, int remainingPending, String statusMessage);
    }

    public interface CastCallback {
        void onResult(boolean success, boolean syncedImmediately, String message);
    }

    private final Context appContext;
    private final SqliteHelper db;
    private final SupabaseClient supabase;
    private final SessionManager session;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public ElectionRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.db = SqliteHelper.getInstance(appContext);
        this.supabase = new SupabaseClient();
        this.session = new SessionManager(appContext);
    }

    public List<Election> getAllElections(boolean includeDrafts) {
        return db.getAllElections(includeDrafts);
    }

    public Election getActiveLiveElection() {
        List<Election> elections = db.getAllElections(false);
        for (Election e : elections) {
            if (e.isLive()) return e;
        }
        return elections.isEmpty() ? null : elections.get(0);
    }

    public Election getElectionById(String electionId) {
        return db.getElectionById(electionId);
    }

    public Map<String, String> getUserVotes(String electionId, String userId) {
        return db.getUserVotesForElection(electionId, userId);
    }

    public int getPendingVoteCount() {
        return db.getPendingUnsyncedVoteCount();
    }

    public int getUserCastElectionCount(String userId) {
        return db.getUserCastElectionCount(userId);
    }

    public boolean isCloudConfigured() {
        return supabase.isConfigured();
    }

    public void castOfficialBallot(String electionId, String userId,
                                   Map<String, String> categoryToCandidate, CastCallback callback) {
        executor.execute(() -> {
            // Strict Separation of Duties: Admin accounts are prohibited from voting
            if (session.getCurrentUser() != null && session.getCurrentUser().isAdmin()) {
                mainHandler.post(() -> callback.onResult(false, false,
                        "Compliance Rule: Admin accounts cannot cast votes."));
                return;
            }
            boolean onlineAndConfigured = supabase.isConfigured() && NetworkUtils.isOnline(appContext);
            // Save to SQLite immediately (is_synced = 0 first so nothing is lost if network fails)
            List<VoteRecord> saved = db.castBallotLocal(electionId, userId, categoryToCandidate, false);
            if (saved.isEmpty()) {
                mainHandler.post(() -> callback.onResult(false, false, "You have already voted in these positions."));
                return;
            }

            if (onlineAndConfigured) {
                boolean pushed = supabase.pushVotes(saved, session.getAccessToken());
                if (pushed) {
                    for (VoteRecord v : saved) db.markVoteSynced(v.id);
                    mainHandler.post(() -> callback.onResult(true, true, "Official ballot cast and synced to cloud!"));
                    return;
                }
            }

            // If Supabase is not configured yet, mark synced in local demo mode if online; otherwise keep queued!
            if (!supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
                for (VoteRecord v : saved) db.markVoteSynced(v.id);
                mainHandler.post(() -> callback.onResult(true, true, "Official ballot recorded!"));
            } else {
                mainHandler.post(() -> callback.onResult(true, false,
                        "Saved offline! Your ballot will auto-sync when connection returns."));
            }
        });
    }

    public void syncPendingVotes(SyncCallback callback) {
        executor.execute(() -> {
            List<VoteRecord> pending = db.getPendingUnsyncedVotes();
            if (pending.isEmpty()) {
                mainHandler.post(() -> callback.onComplete(true, 0, "All votes are up to date."));
                return;
            }

            if (!NetworkUtils.isOnline(appContext)) {
                mainHandler.post(() -> callback.onComplete(false, pending.size(),
                        "Offline — " + pending.size() + " vote(s) waiting for connection."));
                return;
            }

            if (supabase.isConfigured()) {
                boolean ok = supabase.pushVotes(pending, session.getAccessToken());
                if (ok) {
                    for (VoteRecord v : pending) db.markVoteSynced(v.id);
                    mainHandler.post(() -> callback.onComplete(true, 0, "Synced " + pending.size() + " vote(s) to Supabase."));
                } else {
                    mainHandler.post(() -> callback.onComplete(false, pending.size(), "Sync failed. Will retry later."));
                }
            } else {
                // Local demo mode sync
                for (VoteRecord v : pending) db.markVoteSynced(v.id);
                mainHandler.post(() -> callback.onComplete(true, 0, "Synced " + pending.size() + " queued vote(s)."));
            }
        });
    }

    public boolean saveDraftElection(Election election) {
        boolean saved = db.saveDraftElection(election);
        if (saved && supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
            executor.execute(() -> supabase.upsertElection(election, session.getAccessToken()));
        }
        return saved;
    }

    public boolean publishElection(String electionId) {
        boolean updated = db.updateElectionStatus(electionId, Election.STATUS_LIVE);
        if (updated && supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
            Election e = db.getElectionById(electionId);
            if (e != null) executor.execute(() -> supabase.upsertElection(e, session.getAccessToken()));
        }
        return updated;
    }

    public boolean closeElection(String electionId) {
        boolean updated = db.updateElectionStatus(electionId, Election.STATUS_CLOSED);
        if (updated && supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
            Election e = db.getElectionById(electionId);
            if (e != null) executor.execute(() -> supabase.upsertElection(e, session.getAccessToken()));
        }
        return updated;
    }

    public boolean releaseOfficialResults(String electionId) {
        boolean updated = db.releaseOfficialResults(electionId);
        if (updated && supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
            Election e = db.getElectionById(electionId);
            if (e != null) executor.execute(() -> supabase.upsertElection(e, session.getAccessToken()));
        }
        return updated;
    }

    public boolean deleteElection(String electionId) {
        boolean deleted = db.deleteElection(electionId);
        if (deleted && supabase.isConfigured() && NetworkUtils.isOnline(appContext)) {
            executor.execute(() -> supabase.deleteElection(electionId, session.getAccessToken()));
        }
        return deleted;
    }
}
