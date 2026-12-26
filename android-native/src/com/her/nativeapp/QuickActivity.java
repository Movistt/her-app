package com.her.nativeapp;

import android.app.Activity;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONObject;

/** A card that grows out of the widget, on top of the home screen: write a wish or a letter without opening the app. */
public final class QuickActivity extends Activity {
    private float d;
    private Widgets.Look look;
    private View scrim, card;
    private Rect from;
    private boolean closing;
    private final String[][] cats = {{"gift", "Gifts"}, {"place", "Places"}, {"experience", "Experiences"}, {"buy", "To buy"}, {"other", "Other"}};

    private int dp(float v) { return Math.round(v * d); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        overridePendingTransition(0, 0);
        d = getResources().getDisplayMetrics().density;
        Theme.init(this);
        boolean wish = !"letter".equals(getIntent().getAction());
        look = Widgets.look(this, getIntent().getIntExtra("design", 0));
        int bg = (look.bg & 0x00FFFFFF) | 0xFF000000;
        if ((look.bg >>> 24) != 0xFF) bg = 0xFF2A2624; // glass becomes solid so the text stays readable
        from = getIntent().getSourceBounds();

        FrameLayout root = new FrameLayout(this);
        scrim = new View(this); scrim.setBackgroundColor(0x4D000000); scrim.setAlpha(0); scrim.setOnClickListener(v -> close());
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(18), dp(14), dp(18), dp(18));
        box.setBackground(Sheet.rect(bg, dp(28))); box.setElevation(dp(14)); box.setClickable(true);
        LinearLayout head = new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(t(wish ? "New wish" : "New letter", 20, look.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = t("✕", 17, look.sub, false); x.setPadding(dp(12), dp(8), dp(4), dp(8)); x.setOnClickListener(v -> close()); head.addView(x);
        box.addView(head);

        EditText first = field(wish ? "What does she wish for?" : "Title", false); box.addView(first, gap());
        EditText second = field(wish ? "Price (optional)" : "Write to her …", !wish); box.addView(second, gap());

        final String[] cat = {"gift"};
        if (wish) {
            HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); LinearLayout chips = new LinearLayout(this); hs.addView(chips);
            TextView[] cv = new TextView[cats.length];
            Runnable paint = () -> { for (int i = 0; i < cv.length; i++) { boolean on = cats[i][0].equals(cat[0]); cv[i].setTextColor(on ? (look.accent == 0xFFFFFFFF ? 0xFF2B221C : 0xFFFFFFFF) : look.onChip); cv[i].setBackground(Sheet.rect(on ? look.accent : look.chip, dp(16))); } };
            for (int i = 0; i < cats.length; i++) {
                final int k = i; cv[i] = t(cats[i][1], 13, look.onChip, true); cv[i].setPadding(dp(12), dp(7), dp(12), dp(7));
                cv[i].setOnClickListener(v -> { cat[0] = cats[k][0]; paint.run(); });
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.rightMargin = dp(6); chips.addView(cv[i], l);
            }
            paint.run(); box.addView(hs, gap());
        }

        TextView save = t("Save", 16, look.accent == 0xFFFFFFFF ? 0xFF2B221C : 0xFFFFFFFF, true); save.setGravity(Gravity.CENTER); save.setBackground(Sheet.rect(look.accent, dp(22)));
        save.setOnClickListener(v -> {
            String a = first.getText().toString().trim(), s = second.getText().toString().trim();
            if (wish ? a.isEmpty() : a.isEmpty() && s.isEmpty()) { first.requestFocus(); first.setHint(wish ? "Write the wish first" : "Write something first"); return; }
            store(wish, a, s, cat[0]);
            save.setText("Saved ✓");
            save.postDelayed(this::close, 450);
            save.setOnClickListener(null);
        });
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(46)); sl.topMargin = dp(14); box.addView(save, sl);

        ScrollView sv = new ScrollView(this); sv.setClipToPadding(false); sv.setPadding(dp(16), dp(40), dp(16), dp(16)); sv.setVerticalScrollBarEnabled(false); sv.addView(box);
        card = box;
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels, dp(420)), -2, Gravity.CENTER);
        root.addView(sv, cl);
        setContentView(root);

        card.setAlpha(0);
        card.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                card.getViewTreeObserver().removeOnPreDrawListener(this);
                atWidget(); card.setAlpha(0.35f);
                card.animate().translationX(0).translationY(0).scaleX(1).scaleY(1).alpha(1).setDuration(340).setInterpolator(new DecelerateInterpolator(2.2f))
                    .withEndAction(() -> { first.requestFocus(); ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(first, 0); }).start();
                scrim.animate().alpha(1).setDuration(300).start();
                return true;
            }
        });
    }

    /** Puts the card where the tapped widget button is, at its size. */
    private void atWidget() {
        int[] at = new int[2]; card.getLocationOnScreen(at);
        float w = card.getWidth(), h = card.getHeight();
        if (from != null && w > 0 && h > 0) {
            card.setPivotX(w / 2); card.setPivotY(h / 2);
            card.setTranslationX(from.exactCenterX() - (at[0] + w / 2)); card.setTranslationY(from.exactCenterY() - (at[1] + h / 2));
            card.setScaleX(Math.max(0.2f, from.width() / w)); card.setScaleY(Math.max(0.1f, from.height() / h));
        } else { card.setScaleX(0.8f); card.setScaleY(0.8f); }
    }

    private void close() {
        if (closing) return; closing = true;
        View f = getCurrentFocus(); if (f != null) ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        scrim.animate().alpha(0).setDuration(220).start();
        card.animate().alpha(0).scaleX(0.5f).scaleY(0.3f).translationY(from == null ? 0 : (from.exactCenterY() - getResources().getDisplayMetrics().heightPixels / 2f) * 0.6f)
            .setDuration(220).withEndAction(() -> { finishAndRemoveTask(); overridePendingTransition(0, 0); }).start();
    }

    @Override public void onBackPressed() { close(); }

    private void store(boolean wish, String a, String b, String cat) {
        try {
            Store st = new Store(this);
            JSONObject o = new JSONObject().put("id", java.util.UUID.randomUUID().toString()).put("title", a).put("createdAt", System.currentTimeMillis());
            if (wish) o.put("description", "").put("price", b).put("category", cat).put("done", false);
            else o.put("date", "").put("place", "").put("text", b);
            st.ensure(wish ? "wishes" : "letters").put(o);
            st.save();
        } catch (Exception e) { android.util.Log.e("HER", "quick add", e); }
    }

    private TextView t(String s, int sp, int col, boolean bold) {
        TextView v = new TextView(this); v.setText(s); v.setTextSize(sp); v.setTextColor(col); if (bold) v.setTypeface(Typeface.DEFAULT_BOLD); return v;
    }

    private LinearLayout.LayoutParams gap() { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = dp(10); return l; }

    private EditText field(String hint, boolean multi) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextSize(16); e.setTextColor(look.onChip); e.setHintTextColor(look.sub);
        e.setBackground(Sheet.rect(look.chip, dp(14))); e.setPadding(dp(14), dp(12), dp(14), dp(12));
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        if (multi) { type |= InputType.TYPE_TEXT_FLAG_MULTI_LINE; e.setMinLines(4); e.setMaxLines(8); e.setGravity(Gravity.TOP); }
        e.setInputType(type);
        return e;
    }
}
