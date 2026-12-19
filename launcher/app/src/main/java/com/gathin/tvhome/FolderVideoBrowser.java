package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Lists only a user-selected document tree; checks are advisory and never start playback. */
final class FolderVideoBrowser {
    interface Actions { void selected(Uri uri); void chooseFolder(); void chooseFile(); }
    private static final class Item {
        final String id, name; final Uri uri; final boolean directory;
        int message;
        /** An MKV's checked words ("Cannot prepare: DTS audio"), which replace {@code message}; and whether they say it cannot be. */
        String checked; boolean refused;
        Item(String id, String name, Uri uri, boolean directory, int message) {
            this.id = id; this.name = name; this.uri = uri; this.directory = directory; this.message = message;
        }
    }
    /** The words' colours: a file a Cast screen can have, and one it cannot (docs/plans/2026-12-19-mkv-dolby-audio.md). */
    private static final int PREPARABLE = 0xFF8FE3C7, REFUSED = 0xFFFFB4A2;
    private FolderVideoBrowser() { }

    static void show(Activity activity, Uri tree, boolean cast, Actions actions) {
        ArrayList<String> ancestors = new ArrayList<>();
        open(activity, tree, DocumentsContract.getTreeDocumentId(tree), ancestors, cast, actions);
    }

    private static void open(Activity activity, Uri tree, String folder, ArrayList<String> ancestors, boolean cast, Actions actions) {
        android.content.Context window = DashboardDialogs.window(activity);
        AtomicBoolean active = new AtomicBoolean(true);
        ExecutorService worker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "folder-video-check"); t.setDaemon(true); return t; });
        ArrayList<Item> items = new ArrayList<>();
        TextView info = new TextView(window); info.setText(R.string.hb_folder_loading); info.setPadding(24, 12, 24, 12);
        ListView list = new ListView(window);
        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int position) { return items.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                LinearLayout row;
                if (recycled instanceof LinearLayout) row = (LinearLayout) recycled;
                else {
                    row = new LinearLayout(window); row.setOrientation(LinearLayout.VERTICAL); row.setPadding(24, 16, 24, 16);
                    TextView title = new TextView(window); title.setTextSize(16); row.addView(title);
                    TextView detail = new TextView(window); detail.setTextSize(13); detail.setTag(detail.getTextColors()); row.addView(detail);
                }
                Item item = items.get(position);
                ((TextView) row.getChildAt(0)).setText(item.name);
                TextView detail = (TextView) row.getChildAt(1);
                if (item.checked != null) detail.setText(item.checked); else detail.setText(item.message);
                if (item.checked != null) detail.setTextColor(item.refused ? REFUSED : PREPARABLE);
                else detail.setTextColor((android.content.res.ColorStateList) detail.getTag());
                return row;
            }
        };
        list.setAdapter(adapter);
        LinearLayout body = new LinearLayout(window); body.setOrientation(LinearLayout.VERTICAL); body.addView(info);
        body.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        AlertDialog dialog = new AlertDialog.Builder(window).setTitle(R.string.hb_folder_title).setView(body)
                .setNegativeButton(ancestors.isEmpty() ? android.R.string.cancel : R.string.hb_folder_up, (d, w) -> {
                    if (!ancestors.isEmpty()) {
                        ArrayList<String> parent = new ArrayList<>(ancestors); String previous = parent.remove(parent.size() - 1);
                        open(activity, tree, previous, parent, cast, actions);
                    }
                }).setNeutralButton(R.string.hb_folder_single, (d, w) -> actions.chooseFile())
                .setPositiveButton(R.string.hb_folder_another, (d, w) -> actions.chooseFolder()).create();
        dialog.setOnDismissListener(d -> { active.set(false); worker.shutdownNow(); });
        dialog.setOnKeyListener((d, key, event) -> {
            if (key != KeyEvent.KEYCODE_BACK || ancestors.isEmpty()) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) {
                dialog.dismiss();
                ArrayList<String> parent = new ArrayList<>(ancestors); String previous = parent.remove(parent.size() - 1);
                open(activity, tree, previous, parent, cast, actions);
            }
            return true;
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            Item selected = items.get(position); dialog.dismiss();
            if (selected.directory) {
                ArrayList<String> next = new ArrayList<>(ancestors); next.add(folder);
                open(activity, tree, selected.id, next, cast, actions);
            } else actions.selected(selected.uri);
        });
        dialog.show();
        android.view.Window frame = dialog.getWindow();
        if (frame != null) frame.setLayout(-1, (int) (window.getResources().getDisplayMetrics().heightPixels * 0.8));
        worker.execute(() -> {
            ArrayList<Item> found = new ArrayList<>();
            String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE};
            try (Cursor cursor = activity.getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, folder), columns, null, null, null)) {
                if (cursor == null) throw new IllegalStateException();
                while (active.get() && cursor.moveToNext()) {
                    String id = cursor.getString(0), name = cursor.getString(1), mime = cursor.getString(2);
                    if (id == null || name == null) continue;
                    boolean directory = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (!directory && !(mime != null && mime.startsWith("video/") || lower.endsWith(".mkv") || lower.endsWith(".mp4") || lower.endsWith(".webm"))) continue;
                    int message = directory ? R.string.hb_folder_open : cast && CastPlaybackRules.mkv(name) ? R.string.hb_folder_checking : cast && !CastPlaybackRules.supported(name) ? R.string.hb_folder_format : R.string.hb_folder_unknown;
                    found.add(new Item(id, name, DocumentsContract.buildDocumentUriUsingTree(tree, id), directory, message));
                    if (found.size() % 32 == 0) {
                        ArrayList<Item> partial = new ArrayList<>(found);
                        partial.sort(Comparator.comparing((Item item) -> !item.directory).thenComparing(item -> item.name.toLowerCase(Locale.ROOT)));
                        activity.runOnUiThread(() -> {
                            if (!active.get() || activity.isFinishing() || activity.isDestroyed()) return;
                            items.clear(); items.addAll(partial); adapter.notifyDataSetChanged(); info.setText(R.string.hb_folder_advisory);
                        });
                    }
                }
                found.sort(Comparator.comparing((Item item) -> !item.directory).thenComparing(item -> item.name.toLowerCase(Locale.ROOT)));
                activity.runOnUiThread(() -> {
                    if (!active.get() || activity.isFinishing() || activity.isDestroyed()) return;
                    items.clear(); items.addAll(found); adapter.notifyDataSetChanged();
                    info.setText(found.isEmpty() ? R.string.hb_folder_empty : R.string.hb_folder_advisory);
                });
                for (Item item : found) {
                    if (!active.get() || Thread.currentThread().isInterrupted()) break;
                    if (item.message != R.string.hb_folder_checking) continue;
                    android.content.Context app = activity.getApplicationContext();
                    String words; boolean refused = false;
                    try { MkvPlan plan = MkvPreparation.plan(app, item.uri); words = plan.label(app); refused = plan.refused(); }
                    catch (Exception unavailable) { words = null; }
                    final String label = words; final boolean no = refused;
                    activity.runOnUiThread(() -> {
                        if (!active.get() || activity.isFinishing() || activity.isDestroyed()) return;
                        if (label == null) item.message = R.string.hb_folder_unknown; else { item.checked = label; item.refused = no; }
                        adapter.notifyDataSetChanged();
                    });
                }
            } catch (Exception unavailable) {
                activity.runOnUiThread(() -> { if (active.get() && !activity.isFinishing() && !activity.isDestroyed()) info.setText(R.string.hb_folder_unavailable); });
            }
        });
    }
}
