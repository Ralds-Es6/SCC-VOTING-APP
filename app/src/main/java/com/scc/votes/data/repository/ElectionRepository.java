package com.scc.votes.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.scc.votes.data.local.SqliteHelper;
import com.scc.votes.data.remote.SupabaseClient;
import com.scc.votes.model.Candidate;
import com.scc.votes.model.Election;
import com.scc.votes.model.PositionCategory;
import com.scc.votes.model.VoteRecord;
import com.scc.votes.utils.NetworkUtils;
import com.scc.votes.utils.SessionManager;

import java.io.File;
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

    public interface SaveCallback {
        void onResult(boolean localSaved, boolean cloudSynced, String message);
    }

    public boolean hasCloudSession() {
        String token = session.getAccessToken();
        return supabase.isConfigured() && token != null && !token.isEmpty();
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
            // Strict Immutability: Hard-block voting a second time in the same election
            Map<String, String> existing = db.getUserVotesForElection(electionId, userId);
            if (!existing.isEmpty()) {
                mainHandler.post(() -> callback.onResult(false, false,
                        "Integrity Rule: Your official ballot for this election is already cast and locked."));
                return;
            }
            boolean onlineAndConfigured = hasCloudSession() && NetworkUtils.isOnline(appContext);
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

    /**
     * Full 2-way offline-first sync:
     * 1) Pushes any pending local votes (is_synced = 0) up to Supabase.
     * 2) Pulls latest elections, candidates, and cast votes from Supabase into local SQLite.
     */
    public void syncPendingVotes(SyncCallback callback) {
        executor.execute(() -> {
            List<VoteRecord> pending = db.getPendingUnsyncedVotes();

            if (!NetworkUtils.isOnline(appContext)) {
                String msg = pending.isEmpty()
                        ? "Offline — showing cached local data."
                        : "Offline — " + pending.size() + " vote(s) queued for sync.";
                mainHandler.post(() -> callback.onComplete(false, pending.size(), msg));
                return;
            }

            if (!supabase.isConfigured() || !hasCloudSession()) {
                // Local SQLite demo mode (no Supabase JWT session) — do not wipe local data with cloud pull
                for (VoteRecord v : pending) db.markVoteSynced(v.id);
                String msg = !supabase.isConfigured()
                        ? "Up to date (Local SQLite Demo Mode)."
                        : "Local Demo Account — sign in with a registered Supabase account to sync online.";
                mainHandler.post(() -> callback.onComplete(true, 0, msg));
                return;
            }

            // Step 1: Push pending offline votes to Supabase
            int remaining = pending.size();
            if (!pending.isEmpty()) {
                boolean pushed = supabase.pushVotes(pending, session.getAccessToken());
                if (pushed) {
                    for (VoteRecord v : pending) db.markVoteSynced(v.id);
                    remaining = 0;
                }
            }

            // Step 2: Pull latest cloud snapshot (elections + categories + candidates + votes)
            SupabaseClient.CloudSnapshot snap = supabase.fetchCloudSnapshot(session.getAccessToken());
            if (snap != null) {
                db.mergeCloudSnapshot(snap.elections, snap.votes);
                final int finalRem = remaining;
                String msg = finalRem == 0
                        ? "Synced with Supabase Cloud!"
                        : "Cloud refreshed (" + finalRem + " vote(s) still pending).";
                mainHandler.post(() -> callback.onComplete(true, finalRem, msg));
            } else {
                final int finalRem = remaining;
                mainHandler.post(() -> callback.onComplete(false, finalRem,
                        "Could not reach Supabase. Showing cached local data."));
            }
        });
    }

    public boolean isCloudConfigured() {
        return supabase.isConfigured();
    }

    public void saveDraftElectionAsync(Election election, SaveCallback callback) {
        executor.execute(() -> {
            boolean saved = db.saveDraftElection(election);
            if (!saved) {
                mainHandler.post(() -> callback.onResult(false, false,
                        "Cannot edit an already published election."));
                return;
            }

            if (hasCloudSession() && NetworkUtils.isOnline(appContext)) {
                String token = session.getAccessToken();
                boolean updatedPhotoUrls = false;
                int photoUploadFailures = 0;
                for (PositionCategory cat : election.categories) {
                    for (Candidate cand : cat.candidates) {
                        if (cand.photoUrl != null && !cand.photoUrl.isEmpty()
                                && !cand.photoUrl.startsWith("http")) {
                            File local = new File(cand.photoUrl);
                            String publicUrl = supabase.uploadCandidatePhoto(local, cand.id + ".jpg", token);
                            if (!publicUrl.isEmpty()) {
                                cand.photoUrl = publicUrl;
                                updatedPhotoUrls = true;
                            } else {
                                // Never push an unreachable local phone path to Supabase
                                cand.photoUrl = "";
                                photoUploadFailures++;
                            }
                        }
                    }
                }
                if (updatedPhotoUrls) {
                    db.saveDraftElection(election);
                }
                SupabaseClient.OpResult res = supabase.upsertElection(election, token);
                if (res.success) {
                    String baseMsg = election.isLive()
                            ? "Published, locked & synced to Supabase Cloud!"
                            : "Draft saved & synced to Supabase Cloud!";
                    if (photoUploadFailures > 0) {
                        baseMsg += " (" + photoUploadFailures + " photo upload failed)";
                    }
                    final String finalMsg = baseMsg;
                    mainHandler.post(() -> callback.onResult(true, true, finalMsg));
                } else {
                    mainHandler.post(() -> callback.onResult(true, false,
                            "Saved locally, cloud sync error: " + res.errorMessage));
                }
            } else {
                mainHandler.post(() -> callback.onResult(true, false,
                        election.isLive()
                                ? "Election published locally!"
                                : "Draft saved locally!"));
            }
        });
    }

    public boolean publishElection(String electionId) {
        boolean updated = db.updateElectionStatus(electionId, Election.STATUS_LIVE);
        if (updated && hasCloudSession() && NetworkUtils.isOnline(appContext)) {
            executor.execute(() -> supabase.updateElectionStatusRemote(
                    electionId, Election.STATUS_LIVE, false, session.getAccessToken()));
        }
        return updated;
    }

    public boolean closeElection(String electionId) {
        boolean updated = db.updateElectionStatus(electionId, Election.STATUS_CLOSED);
        if (updated && hasCloudSession() && NetworkUtils.isOnline(appContext)) {
            executor.execute(() -> supabase.updateElectionStatusRemote(
                    electionId, Election.STATUS_CLOSED, false, session.getAccessToken()));
        }
        return updated;
    }

    public boolean releaseOfficialResults(String electionId) {
        boolean updated = db.releaseOfficialResults(electionId);
        if (updated && hasCloudSession() && NetworkUtils.isOnline(appContext)) {
            executor.execute(() -> supabase.updateElectionStatusRemote(
                    electionId, Election.STATUS_CLOSED, true, session.getAccessToken()));
        }
        return updated;
    }

    public boolean deleteElection(String electionId) {
        boolean deleted = db.deleteElection(electionId);
        if (deleted && hasCloudSession() && NetworkUtils.isOnline(appContext)) {
            executor.execute(() -> supabase.deleteElection(electionId, session.getAccessToken()));
        }
        return deleted;
    }
}
