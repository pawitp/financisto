package ru.orangesoftware.financisto.suggest;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What was applied of recent batches, by app and batch id, so that a batch sent again (the app
 * never got the answer, or the user opened the same suggestion twice) shows what is already done
 * instead of offering to add it a second time. A change counts as done only if it is the same
 * change, by its digest, so a revised batch that reuses an id is offered again. Keeps the last
 * {@link #KEEP} batches.
 */
public final class AppliedBatches {

    private static final String PREFS = "suggestions";
    private static final String KEY = "applied_batches";
    static final int KEEP = 100;

    private AppliedBatches() {
    }

    /** The outcomes already applied of this batch from this app, by change; null entries for the rest. */
    public static Outcome[] load(Context context, String caller, Suggestion s) {
        Outcome[] outcomes = new Outcome[s.changes.size()];
        JSONObject entry = all(context).optJSONObject(key(caller, s));
        if (entry == null || entry.optInt("n", -1) != outcomes.length) {
            return outcomes;
        }
        JSONObject applied = entry.optJSONObject("applied");
        if (applied == null) {
            return outcomes;
        }
        for (Iterator<String> it = applied.keys(); it.hasNext(); ) {
            String index = it.next();
            try {
                int i = Integer.parseInt(index);
                JSONObject saved = applied.getJSONObject(index);
                Outcome o = Outcome.fromJson(saved);
                if (i >= 0 && i < outcomes.length && o.isApplied()
                        && s.changes.get(i).digest != null && s.changes.get(i).digest.equals(saved.optString("digest"))) {
                    outcomes[i] = o;
                }
            } catch (NumberFormatException | JSONException e) {
                // Skip an entry that cannot be read.
            }
        }
        return outcomes;
    }

    /** Remembers the applied outcomes of this batch, if any. */
    public static void save(Context context, String caller, Suggestion s, Outcome[] outcomes) {
        JSONObject applied = new JSONObject();
        try {
            for (int i = 0; i < outcomes.length; i++) {
                if (outcomes[i] != null && outcomes[i].isApplied()) {
                    applied.put(Integer.toString(i), outcomes[i].toJson().put("digest", s.changes.get(i).digest));
                }
            }
            if (applied.length() == 0) {
                return;
            }
            JSONObject all = all(context);
            // Another screen with the same batch may have applied other changes: keep those too.
            JSONObject earlier = all.optJSONObject(key(caller, s));
            JSONObject earlierApplied = earlier != null && earlier.optInt("n", -1) == outcomes.length ? earlier.optJSONObject("applied") : null;
            if (earlierApplied != null) {
                for (Iterator<String> it = earlierApplied.keys(); it.hasNext(); ) {
                    String index = it.next();
                    if (!applied.has(index)) {
                        applied.put(index, earlierApplied.get(index));
                    }
                }
            }
            all.put(key(caller, s), new JSONObject()
                    .put("n", outcomes.length)
                    .put("t", System.currentTimeMillis())
                    .put("applied", applied));
            prune(all);
            // Written now: the app may be stopped soon after a change is applied.
            prefs(context).edit().putString(KEY, all.toString()).commit();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void prune(JSONObject all) {
        if (all.length() <= KEEP) {
            return;
        }
        List<String> keys = new ArrayList<>();
        for (Iterator<String> it = all.keys(); it.hasNext(); ) {
            keys.add(it.next());
        }
        keys.sort((a, b) -> Long.compare(all.optJSONObject(b).optLong("t"), all.optJSONObject(a).optLong("t")));
        for (String key : keys.subList(KEEP, keys.size())) {
            all.remove(key);
        }
    }

    private static String key(String caller, Suggestion s) {
        return new JSONArray().put(caller).put(s.id).toString();
    }

    private static JSONObject all(Context context) {
        String json = prefs(context).getString(KEY, null);
        if (json != null) {
            try {
                return new JSONObject(json);
            } catch (JSONException e) {
                // Start again.
            }
        }
        return new JSONObject();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
