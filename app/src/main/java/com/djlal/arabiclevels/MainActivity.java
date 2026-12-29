package com.djlal.arabiclevels;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.ProgressBar;
import java.io.File;
import android.media.MediaPlayer;
import android.content.res.AssetFileDescriptor;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = 0xFFF7F1E3, INK = 0xFF22312B, MUTED = 0xFF6B6250;
    private static final int GOLD = 0xFFB8860B, CARD = 0xFFFFFFFF, LINE = 0xFFE3D9C2;
    private static final int GREEN = 0xFF1E7A46, RED = 0xFFB3261E;
    private Typeface font;
    private SharedPreferences prefs;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    // حالة التنقل
    private int screen = 0; // 0 رئيسية، 1 دروس مستوى، 2 درس، 3 تدريب، 4 نتيجة، 5 قائمة النصوص، 6 قراءة نص
    private int textIdx = 0;
    private ScrollView currentScroll;
    private int textsScrollY = 0;
    private int levelIdx = 0, lessonIdx = 0;
    private boolean isTest = false;
    private Content.Q[] quiz;
    private int qIdx = 0, score = 0;
    private boolean answered = false;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try { font = Typeface.createFromAsset(getAssets(), "fonts/ScheherazadeNew-Medium.ttf"); }
        catch (Exception e) { font = Typeface.DEFAULT; }
        prefs = getSharedPreferences("progress", MODE_PRIVATE);
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int r = tts.setLanguage(new Locale("ar"));
                ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
                tts.setSpeechRate(0.85f);
            }
        });
        showHome();
        maybeCheckUpdates();
    }

    @Override protected void onDestroy() {
        stopAudio();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (screen == 6) { showTextsList(); }
        else if (screen == 5) { showHome(); }
        else if (screen == 4 || screen == 3) { showLessons(levelIdx); }
        else if (screen == 2) { showLessons(levelIdx); }
        else if (screen == 1) { showHome(); }
        else super.onBackPressed();
    }

    // ---------- أدوات واجهة ----------
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView tv(String text, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(font, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setIncludeFontPadding(true);
        t.setLineSpacing(0, 1.28f);
        return t;
    }

    private GradientDrawable round(int fill, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return l;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        return p;
    }

    private Button bigButton(String text, int fill, int textColor) {
        Button btn = new Button(this);
        btn.setText(text); btn.setTextSize(21); btn.setTextColor(textColor);
        btn.setTypeface(font, Typeface.BOLD);
        btn.setIncludeFontPadding(true);
        btn.setBackground(round(fill, 0, 16));
        btn.setMinHeight(dp(68));
        btn.setPadding(dp(16), dp(10), dp(16), dp(10));
        btn.setAllCaps(false);
        return btn;
    }

    private void setScreen(LinearLayout content, View bottomBar) {
        stopAudio();
        LinearLayout root = column();
        root.setBackgroundColor(BG);
        ScrollView sv = new ScrollView(this);
        currentScroll = sv;
        sv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        content.setPadding(dp(16), dp(16), dp(16), dp(20));
        sv.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (bottomBar != null) root.addView(bottomBar);
        setContentView(root);
    }

    private LinearLayout bottomBar(Button btn) {
        LinearLayout bar = column();
        bar.setBackgroundColor(BG);
        bar.setPadding(dp(16), dp(8), dp(16), dp(14));
        bar.addView(btn, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        return bar;
    }

    private View progressBar(int done, int total, int color) {
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        track.setBackground(round(0xFFE9DFC8, 0, 8));
        int pct = total == 0 ? 0 : Math.round(100f * done / total);
        View fill = new View(this);
        fill.setBackground(round(color, 0, 8));
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(12), pct));
        View rest = new View(this);
        track.addView(rest, new LinearLayout.LayoutParams(0, dp(12), 100 - pct));
        return track;
    }

    private String starsText(int n) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 3; i++) s.append(i < n ? "★" : "☆");
        return s.toString();
    }

    private int lessonStars(int li, int si) { return prefs.getInt("stars_" + li + "_" + si, 0); }
    private int testBest(int li) { return prefs.getInt("test_" + li, -1); }

    private int totalStars() {
        int s = 0;
        for (int i = 0; i < Content.LEVELS.length; i++)
            for (int j = 0; j < Content.LEVELS[i].lessons.length; j++) s += lessonStars(i, j);
        return s;
    }
    private int maxStars() {
        int s = 0;
        for (Content.Level l : Content.LEVELS) s += l.lessons.length * 3;
        return s;
    }

    // ---------- الشاشة الرئيسية ----------
    private void showHome() {
        screen = 0;
        LinearLayout c = column();

        LinearLayout header = column();
        GradientDrawable hg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF0E6B5C, 0xFF083F36});
        hg.setCornerRadius(dp(22));
        header.setBackground(hg);
        header.setPadding(dp(20), dp(18), dp(20), dp(18));
        TextView title = tv("تَعَلُّمُ الْعَرَبِيَّةِ بِالْمُسْتَوَيَاتِ", 32, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        header.addView(title);
        TextView sub = tv("نَبْدَأُ مِنَ الْإِمْلَاءِ وَالْقَوَاعِدِ مُبَاشَرَةً، خُطْوَةً فَوْقَ خُطْوَةٍ حَتَّى الْإِعْرَابِ الْكَامِلِ",
                19, 0xFFF3E5C0, false);
        sub.setGravity(Gravity.CENTER);
        header.addView(sub, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4));
        c.addView(header);

        LinearLayout prog = column();
        prog.setBackground(round(CARD, LINE, 18));
        prog.setPadding(dp(16), dp(12), dp(16), dp(14));
        TextView pt = tv("نُجُومِي: " + totalStars() + " مِنْ " + maxStars() + "  ★", 21, GOLD, true);
        pt.setGravity(Gravity.CENTER);
        prog.addView(pt);
        prog.addView(progressBar(totalStars(), maxStars(), GOLD),
                lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(12), 8));
        c.addView(prog, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        LinearLayout textsCard = column();
        GradientDrawable tg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF8A5A00, 0xFF6B4400});
        tg.setCornerRadius(dp(20));
        textsCard.setBackground(tg);
        textsCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        textsCard.setClickable(true); textsCard.setFocusable(true);
        TextView tct = tv("نُصُوصٌ لِلْقِرَاءَةِ", 27, Color.WHITE, true);
        tct.setGravity(Gravity.CENTER);
        textsCard.addView(tct);
        TextView tcd = tv(Texts.TEXTS.length + " نَصًّا لِلْقِرَاءَةِ فَقَطْ، فِي خَمْسِ مَجْمُوعَاتٍ — قَرَأْتُ " + readCount() + " مِنْهَا",
                18, 0xFFF3E5C0, false);
        tcd.setGravity(Gravity.CENTER);
        textsCard.addView(tcd);
        textsCard.addView(progressBar(readCount(), Texts.TEXTS.length, 0xFFF0C850),
                lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(12), 8));
        textsCard.setOnClickListener(v -> { textsScrollY = 0; showTextsList(); });
        c.addView(textsCard, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        for (int i = 0; i < Content.LEVELS.length; i++) {
            final int li = i;
            Content.Level lv = Content.LEVELS[i];
            int done = 0;
            for (int j = 0; j < lv.lessons.length; j++) if (lessonStars(i, j) > 0) done++;

            LinearLayout card = column();
            card.setBackground(round(CARD, LINE, 20));
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            card.setClickable(true); card.setFocusable(true);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView num = tv(String.valueOf(i + 1), 26, Color.WHITE, true);
            num.setGravity(Gravity.CENTER);
            num.setBackground(round(lv.color, 0, 28));
            row.addView(num, new LinearLayout.LayoutParams(dp(56), dp(56)));
            LinearLayout texts = column();
            texts.setPadding(dp(12), 0, 0, 0);
            texts.addView(tv(lv.title, 25, lv.color, true));
            texts.addView(tv(lv.sub, 18, MUTED, false));
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row);

            String info = lv.lessons.length + " دُرُوسٍ + اخْتِبَارُ مُسْتَوًى";
            if (done > 0) info += "   •   أَنْجَزْتُ " + done + " مِنْ " + lv.lessons.length;
            if (testBest(i) >= 0) info += "   •   الْاِخْتِبَارُ: " + testBest(i) + "%";
            card.addView(tv(info, 17, MUTED, false),
                    lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));
            card.addView(progressBar(done, lv.lessons.length, lv.color),
                    lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(12), 6));
            card.setOnClickListener(v -> showLessons(li));
            c.addView(card, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        }

        Button checkBtn = bigButton("فَحْصُ التَّحْدِيثَاتِ", 0xFFE9DFC8, INK);
        checkBtn.setTextSize(19); checkBtn.setMinHeight(dp(56));
        checkBtn.setOnClickListener(v -> checkUpdatesManually(checkBtn));
        c.addView(checkBtn, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16));

        TextView note = tv("الدُّرُوسُ وَالنُّصُوصُ تَعْمَلُ دُونَ إِنْتَرْنِتٍ وَدُونَ إِعْلَانَاتٍ، وَالْإِنْتَرْنِتُ لِفَحْصِ التَّحْدِيثَاتِ فَقَطْ.",
                16, MUTED, false);
        note.setGravity(Gravity.CENTER);
        c.addView(note, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16));
        setScreen(c, null);
    }

    // ---------- دروس مستوى ----------
    private void showLessons(int li) {
        screen = 1; levelIdx = li;
        Content.Level lv = Content.LEVELS[li];
        LinearLayout c = column();

        Button back = bigButton("رُجُوعٌ إِلَى الْمُسْتَوَيَاتِ", 0xFFE9DFC8, INK);
        back.setTextSize(19); back.setMinHeight(dp(52));
        back.setOnClickListener(v -> showHome());
        c.addView(back);

        TextView title = tv(lv.title, 30, lv.color, true);
        title.setGravity(Gravity.CENTER);
        c.addView(title, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        TextView sub = tv(lv.sub, 19, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        if (!audioPackReady()) {
            Button dlAudio = bigButton("تَنْزِيلُ صَوْتِ جُودٍ لِلنُّصُوصِ (مَرَّةً وَاحِدَةً)", GOLD, Color.WHITE);
            dlAudio.setTextSize(19);
            dlAudio.setOnClickListener(v -> downloadAudioPack(null));
            c.addView(dlAudio, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
            TextView dlNote = tv("حَجْمُ الْحُزْمَةِ نَحْوُ 9 مِيغَابَايْتَ، وَبَعْدَ تَنْزِيلِهَا يَعْمَلُ الِاسْتِمَاعُ دُونَ إِنْتَرْنِتٍ.",
                    16, MUTED, false);
            dlNote.setGravity(Gravity.CENTER);
            c.addView(dlNote, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        } else {
            TextView ready = tv("صَوْتُ جُودٍ جَاهِزٌ لِلنُّصُوصِ دُونَ إِنْتَرْنِتٍ ✓", 17, GREEN, true);
            ready.setGravity(Gravity.CENTER);
            c.addView(ready, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        }

        for (int j = 0; j < lv.lessons.length; j++) {
            final int si = j;
            Content.Lesson ls = lv.lessons[j];
            LinearLayout card = column();
            card.setBackground(round(CARD, LINE, 18));
            card.setPadding(dp(16), dp(12), dp(16), dp(12));
            card.setClickable(true); card.setFocusable(true);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = column();
            texts.addView(tv((j + 1) + ". " + ls.title, 23, INK, true));
            texts.addView(tv(ls.sub, 17, MUTED, false));
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView st = tv(starsText(lessonStars(li, j)), 22, GOLD, true);
            row.addView(st);
            card.addView(row);
            card.setOnClickListener(v -> showLesson(li, si));
            c.addView(card, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        }

        LinearLayout testCard = column();
        testCard.setBackground(round(0xFFFFF6DE, GOLD, 18));
        testCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        testCard.setClickable(true); testCard.setFocusable(true);
        TextView tt = tv("اِخْتِبَارُ " + lv.title, 24, 0xFF7A5A00, true);
        tt.setGravity(Gravity.CENTER);
        testCard.addView(tt);
        String ts = testBest(li) >= 0
                ? "أَفْضَلُ نَتِيجَةٍ لَكَ: " + testBest(li) + "% — حَاوِلْ تَحْسِينَهَا"
                : lv.test.length + " أَسْئِلَةٍ مِنْ دُرُوسِ هَذَا الْمُسْتَوَى كُلِّهَا";
        TextView td = tv(ts, 17, MUTED, false);
        td.setGravity(Gravity.CENTER);
        testCard.addView(td);
        testCard.setOnClickListener(v -> startQuiz(li, -1, true));
        c.addView(testCard, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16));
        setScreen(c, null);
    }

    // ---------- صفحة الدرس ----------
    private void showLesson(int li, int si) {
        screen = 2; levelIdx = li; lessonIdx = si;
        Content.Level lv = Content.LEVELS[li];
        Content.Lesson ls = lv.lessons[si];
        LinearLayout c = column();

        Button back = bigButton("رُجُوعٌ إِلَى الدُّرُوسِ", 0xFFE9DFC8, INK);
        back.setTextSize(19); back.setMinHeight(dp(52));
        back.setOnClickListener(v -> showLessons(li));
        c.addView(back);

        TextView title = tv(ls.title, 30, lv.color, true);
        title.setGravity(Gravity.CENTER);
        c.addView(title, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        TextView sub = tv(ls.sub, 19, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);

        LinearLayout ruleCard = column();
        ruleCard.setBackground(round(CARD, LINE, 18));
        ruleCard.setPadding(dp(16), dp(12), dp(16), dp(14));
        ruleCard.addView(tv("الْقَاعِدَةُ", 22, lv.color, true));
        ruleCard.addView(tv(ls.rule, 21, INK, false),
                lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4));
        c.addView(ruleCard, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        LinearLayout exCard = column();
        exCard.setBackground(round(0xFFFFF6DE, LINE, 18));
        exCard.setPadding(dp(16), dp(12), dp(16), dp(14));
        exCard.addView(tv("أَمْثِلَةٌ — الْكَلِمَةُ الْمَقْصُودَةُ مُلَوَّنَةٌ", 22, 0xFF7A5A00, true));
        for (String[] e : ls.examples) {
            TextView sentence = tv("", 24, INK, false);
            sentence.setText(highlight(e[0], e[1], lv.color));
            exCard.addView(sentence, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
            exCard.addView(tv(e[2], 17, MUTED, false));
        }
        c.addView(exCard, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        Button start = bigButton("اِبْدَأِ التَّدْرِيبَاتِ (" + ls.qs.length + " أَسْئِلَةٍ)", lv.color, Color.WHITE);
        start.setOnClickListener(v -> startQuiz(li, si, false));
        setScreen(c, bottomBar(start));
    }

    private SpannableString highlight(String sentence, String word, int color) {
        SpannableString s = new SpannableString(sentence);
        int i = sentence.indexOf(word);
        if (i >= 0) {
            s.setSpan(new ForegroundColorSpan(color), i, i + word.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s.setSpan(new StyleSpan(Typeface.BOLD), i, i + word.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }

    // ---------- التدريبات والاختبار ----------
    private void startQuiz(int li, int si, boolean test) {
        levelIdx = li; lessonIdx = si; isTest = test;
        quiz = test ? Content.LEVELS[li].test : Content.LEVELS[li].lessons[si].qs;
        qIdx = 0; score = 0;
        showQuestion();
    }

    private void showQuestion() {
        screen = 3; answered = false;
        Content.Level lv = Content.LEVELS[levelIdx];
        Content.Q q = quiz[qIdx];
        LinearLayout c = column();

        String head = (isTest ? "اِخْتِبَارُ " + lv.title : lv.lessons[lessonIdx].title)
                + "   •   سُؤَالُ " + (qIdx + 1) + " مِنْ " + quiz.length;
        TextView h = tv(head, 18, MUTED, true);
        h.setGravity(Gravity.CENTER);
        c.addView(h);
        c.addView(progressBar(qIdx, quiz.length, lv.color),
                lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(12), 8));

        LinearLayout qCard = column();
        qCard.setBackground(round(CARD, LINE, 18));
        qCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        qCard.addView(tv(q.q, 24, INK, true));
        c.addView(qCard, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        LinearLayout feedback = column();
        feedback.setVisibility(View.GONE);

        Button next = bigButton(qIdx + 1 < quiz.length ? "السُّؤَالُ التَّالِي" : "عَرْضُ النَّتِيجَةِ",
                lv.color, Color.WHITE);
        next.setVisibility(View.GONE);
        next.setOnClickListener(v -> {
            qIdx++;
            if (qIdx < quiz.length) showQuestion(); else showResult();
        });

        if (q.dict != null) {
            Button listen = bigButton("اِسْتَمِعْ إِلَى الْجُمْلَةِ", GOLD, Color.WHITE);
            listen.setOnClickListener(v -> playDictation(q.dict));
            c.addView(listen, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

            EditText input = new EditText(this);
            input.setHint("اُكْتُبِ الْجُمْلَةَ هُنَا…");
            input.setTextSize(22); input.setTextColor(INK);
            input.setHintTextColor(MUTED);
            input.setTypeface(font);
            input.setIncludeFontPadding(false);
            input.setBackground(round(CARD, LINE, 16));
            input.setPadding(dp(16), dp(14), dp(16), dp(14));
            input.setMinHeight(dp(64));
            input.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            input.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            c.addView(input, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));

            TextView shown = tv("", 21, MUTED, false);
            shown.setGravity(Gravity.CENTER);
            shown.setVisibility(View.GONE);
            c.addView(shown, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));

            Button showText = bigButton("لَا أَسْمَعُ صَوْتًا — أَظْهِرِ النَّصَّ", 0xFFE9DFC8, INK);
            showText.setTextSize(18); showText.setMinHeight(dp(52));
            showText.setOnClickListener(v -> {
                shown.setText("الْجُمْلَةُ: " + q.dict);
                shown.setVisibility(View.VISIBLE);
            });
            c.addView(showText, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));

            Button check = bigButton("تَحَقَّقْ مِنْ إِجَابَتِي", lv.color, Color.WHITE);
            check.setOnClickListener(v -> {
                if (answered) return;
                String typed = input.getText().toString().trim();
                if (typed.isEmpty()) {
                    Toast.makeText(this, "اُكْتُبِ الْجُمْلَةَ أَوَّلًا", Toast.LENGTH_SHORT).show();
                    return;
                }
                answered = true;
                boolean ok = normalize(typed).equals(normalize(q.dict));
                if (ok) score++;
                input.setEnabled(false); check.setEnabled(false);
                showFeedback(feedback, ok,
                        (ok ? "أَحْسَنْتَ! كَتَبْتَهَا صَحِيحَةً. " : "لَيْسَتْ صَحِيحَةً تَمَامًا. الْجُمْلَةُ هِيَ: «" + q.dict + "». ")
                                + q.why);
                next.setVisibility(View.VISIBLE);
            });
            c.addView(check, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        } else {
            Button[] optBtns = new Button[q.opts.length];
            for (int i = 0; i < q.opts.length; i++) {
                final int oi = i;
                Button b = bigButton(q.opts[i], CARD, INK);
                b.setBackground(round(CARD, LINE, 16));
                b.setOnClickListener(v -> {
                    if (answered) return;
                    answered = true;
                    boolean ok = oi == q.correct;
                    if (ok) score++;
                    for (int j = 0; j < optBtns.length; j++) {
                        optBtns[j].setEnabled(false);
                        if (j == q.correct) {
                            optBtns[j].setBackground(round(0xFFDFF2E4, GREEN, 16));
                            optBtns[j].setTextColor(GREEN);
                        } else if (j == oi) {
                            optBtns[j].setBackground(round(0xFFFBE3E1, RED, 16));
                            optBtns[j].setTextColor(RED);
                        }
                    }
                    showFeedback(feedback, ok, (ok ? "أَحْسَنْتَ! " : "لَيْسَتْ هِيَ. ") + q.why);
                    next.setVisibility(View.VISIBLE);
                });
                optBtns[i] = b;
                c.addView(b, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
            }
        }

        c.addView(feedback, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        setScreen(c, bottomBar(next));
    }

    private void showFeedback(LinearLayout feedback, boolean ok, String text) {
        feedback.removeAllViews();
        feedback.setBackground(round(ok ? 0xFFDFF2E4 : 0xFFFFF1D6, ok ? GREEN : GOLD, 16));
        feedback.setPadding(dp(16), dp(10), dp(16), dp(12));
        feedback.addView(tv(ok ? "إِجَابَةٌ صَحِيحَةٌ" : "تَعَلَّمْ مِنَ الْخَطَأِ", 21, ok ? GREEN : 0xFF7A5A00, true));
        feedback.addView(tv(text, 20, INK, false));
        feedback.setVisibility(View.VISIBLE);
    }

    private void speak(String text) {
        if (ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dictation");
        } else {
            Toast.makeText(this, "لَا يُوجَدُ صَوْتٌ عَرَبِيٌّ فِي هَذَا الْهَاتِفِ، اِضْغَطْ «أَظْهِرِ النَّصَّ»",
                    Toast.LENGTH_LONG).show();
        }
    }

    // تطبيع للإملاء: حذف التشكيل والتطويل وعلامات الترقيم، وإبقاء الهمزات والتاءين كما هي
    static String normalize(String s) {
        StringBuilder out = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch >= 'ً' && ch <= 'ٟ') continue;      // التشكيل والتنوين
            if (ch == 'ٰ' || ch == 'ـ') continue;          // ألف خنجرية وتطويل
            if (".,،؛:؟!«»\"'()".indexOf(ch) >= 0) continue;
            out.append(ch);
        }
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    // ---------- النتيجة ----------
    private void showResult() {
        screen = 4;
        Content.Level lv = Content.LEVELS[levelIdx];
        int total = quiz.length;
        int pct = Math.round(100f * score / total);
        int stars = pct >= 90 ? 3 : pct >= 70 ? 2 : pct >= 50 ? 1 : 0;

        if (isTest) {
            if (pct > testBest(levelIdx))
                prefs.edit().putInt("test_" + levelIdx, pct).apply();
        } else {
            if (stars > lessonStars(levelIdx, lessonIdx))
                prefs.edit().putInt("stars_" + levelIdx + "_" + lessonIdx, stars).apply();
        }

        LinearLayout c = column();
        LinearLayout card = column();
        card.setBackground(round(CARD, LINE, 22));
        card.setPadding(dp(20), dp(20), dp(20), dp(20));

        TextView st = tv(starsText(stars), 54, GOLD, true);
        st.setGravity(Gravity.CENTER);
        card.addView(st);
        String msg = pct >= 90 ? "مُمْتَازٌ! أَتْقَنْتَ هَذَا الدَّرْسَ"
                : pct >= 70 ? "جَيِّدٌ جِدًّا، وَاصِلِ التَّقَدُّمَ"
                : pct >= 50 ? "بِدَايَةٌ طَيِّبَةٌ، أَعِدِ الدَّرْسَ لِتَثْبِيتِهِ"
                : "لَا بَأْسَ، أَعِدْ قِرَاءَةَ الْقَاعِدَةِ ثُمَّ حَاوِلْ مِنْ جَدِيدٍ";
        if (isTest) msg = pct >= 70 ? "أَحْسَنْتَ! أَنْتَ جَاهِزٌ لِلْمُسْتَوَى التَّالِي"
                : "رَاجِعْ دُرُوسَ هَذَا الْمُسْتَوَى ثُمَّ أَعِدِ الْاِخْتِبَارَ";
        TextView m = tv(msg, 26, lv.color, true);
        m.setGravity(Gravity.CENTER);
        card.addView(m, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));
        TextView sc = tv("نَتِيجَتُكَ: " + score + " مِنْ " + total + "  (" + pct + "%)", 22, INK, false);
        sc.setGravity(Gravity.CENTER);
        card.addView(sc, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        c.addView(card, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 20));

        Button retry = bigButton(isTest ? "إِعَادَةُ الْاِخْتِبَارِ" : "إِعَادَةُ التَّدْرِيبَاتِ", 0xFFE9DFC8, INK);
        retry.setOnClickListener(v -> startQuiz(levelIdx, lessonIdx, isTest));
        c.addView(retry, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 16));

        Button backBtn = bigButton("الْعَوْدَةُ إِلَى الدُّرُوسِ", lv.color, Color.WHITE);
        backBtn.setOnClickListener(v -> showLessons(levelIdx));
        setScreen(c, bottomBar(backBtn));
    }

    // ---------- نصوص للقراءة ----------
    private int readCount() {
        int n = 0;
        for (int i = 0; i < Texts.TEXTS.length; i++)
            if (prefs.getBoolean("read_" + i, false)) n++;
        return n;
    }

    private void showTextsList() {
        screen = 5;
        LinearLayout c = column();
        Button back = bigButton("رُجُوعٌ إِلَى الرَّئِيسِيَّةِ", 0xFFE9DFC8, INK);
        back.setTextSize(19); back.setMinHeight(dp(52));
        back.setOnClickListener(v -> showHome());
        c.addView(back);
        TextView title = tv("نُصُوصٌ لِلْقِرَاءَةِ", 30, 0xFF8A5A00, true);
        title.setGravity(Gravity.CENTER);
        c.addView(title, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        TextView sub = tv(Texts.TEXTS.length + " نَصًّا — قَرَأْتُ " + readCount() + " مِنْهَا. اِخْتَرْ نَصًّا وَاقْرَأْهُ بِهُدُوءٍ.",
                18, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub);
        c.addView(progressBar(readCount(), Texts.TEXTS.length, GOLD),
                lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(12), 8));

        String lastCat = "";
        for (int i = 0; i < Texts.TEXTS.length; i++) {
            final int ti = i;
            String[] t = Texts.TEXTS[i];
            if (!t[1].equals(lastCat)) {
                lastCat = t[1];
                TextView cat = tv(t[1], 23, 0xFF8A5A00, true);
                c.addView(cat, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 18));
            }
            boolean read = prefs.getBoolean("read_" + i, false);
            LinearLayout card = column();
            card.setBackground(round(read ? 0xFFF3EAD2 : CARD, LINE, 16));
            card.setPadding(dp(16), dp(10), dp(16), dp(10));
            card.setClickable(true); card.setFocusable(true);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView num = tv(String.valueOf(i + 1), 20, Color.WHITE, true);
            num.setGravity(Gravity.CENTER);
            num.setBackground(round(read ? GOLD : 0xFF8A5A00, 0, 22));
            row.addView(num, new LinearLayout.LayoutParams(dp(46), dp(46)));
            TextView tt = tv(t[0], 22, INK, true);
            tt.setPadding(dp(12), 0, 0, 0);
            row.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (read) row.addView(tv("قَرَأْتُهُ ✓", 17, GREEN, true));
            card.addView(row);
            card.setOnClickListener(v -> {
                if (currentScroll != null) textsScrollY = currentScroll.getScrollY();
                showText(ti);
            });
            c.addView(card, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        }
        setScreen(c, null);
        if (textsScrollY > 0) {
            final ScrollView sv = currentScroll;
            sv.post(() -> sv.scrollTo(0, textsScrollY));
        }
    }

    private void showText(int ti) {
        screen = 6; textIdx = ti;
        String[] t = Texts.TEXTS[ti];
        LinearLayout c = column();
        Button back = bigButton("رُجُوعٌ إِلَى النُّصُوصِ", 0xFFE9DFC8, INK);
        back.setTextSize(19); back.setMinHeight(dp(52));
        back.setOnClickListener(v -> showTextsList());
        c.addView(back);

        TextView meta = tv(t[1] + "  •  النَّصُّ " + (ti + 1) + " مِنْ " + Texts.TEXTS.length, 17, MUTED, true);
        meta.setGravity(Gravity.CENTER);
        c.addView(meta, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        TextView title = tv(t[0], 31, 0xFF8A5A00, true);
        title.setGravity(Gravity.CENTER);
        c.addView(title);

        // أدوات: تكبير وتصغير واستماع
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button smaller = bigButton("تَصْغِيرُ الْخَطِّ", CARD, INK);
        smaller.setTextSize(18); smaller.setMinHeight(dp(54));
        smaller.setBackground(round(CARD, LINE, 14));
        smaller.setOnClickListener(v -> {
            int sz = Math.max(19, prefs.getInt("readSize", 24) - 2);
            prefs.edit().putInt("readSize", sz).apply(); showText(textIdx);
        });
        Button bigger = bigButton("تَكْبِيرُ الْخَطِّ", CARD, INK);
        bigger.setTextSize(18); bigger.setMinHeight(dp(54));
        bigger.setBackground(round(CARD, LINE, 14));
        bigger.setOnClickListener(v -> {
            int sz = Math.min(34, prefs.getInt("readSize", 24) + 2);
            prefs.edit().putInt("readSize", sz).apply(); showText(textIdx);
        });
        Button listen = bigButton("اِسْتَمِعْ إِلَى النَّصِّ", GOLD, Color.WHITE);
        listen.setTextSize(18); listen.setMinHeight(dp(54));
        listen.setOnClickListener(v -> playTextAudio(ti, listen));
        tools.addView(bigger, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mid.setMarginStart(dp(8)); mid.setMarginEnd(dp(8));
        tools.addView(smaller, mid);
        tools.addView(listen, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        c.addView(tools, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));

        LinearLayout bodyCard = column();
        bodyCard.setBackground(round(CARD, LINE, 20));
        bodyCard.setPadding(dp(18), dp(14), dp(18), dp(16));
        TextView body = tv(t[2], prefs.getInt("readSize", 24), INK, false);
        body.setLineSpacing(0, 1.35f);
        bodyCard.addView(body);
        c.addView(bodyCard, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button prev = bigButton("النَّصُّ السَّابِقُ", 0xFFE9DFC8, INK);
        prev.setEnabled(ti > 0);
        if (ti == 0) prev.setTextColor(MUTED);
        prev.setOnClickListener(v -> { if (textIdx > 0) showText(textIdx - 1); });
        Button done = bigButton(ti + 1 < Texts.TEXTS.length ? "أَنْهَيْتُ الْقِرَاءَةَ — النَّصُّ التَّالِي" : "أَنْهَيْتُ الْقِرَاءَةَ",
                0xFF8A5A00, Color.WHITE);
        done.setOnClickListener(v -> {
            prefs.edit().putBoolean("read_" + textIdx, true).apply();
            if (textIdx + 1 < Texts.TEXTS.length) showText(textIdx + 1);
            else showTextsList();
        });
        nav.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pp.setMarginStart(dp(8));
        nav.addView(prev, pp);
        LinearLayout bar = column();
        bar.setBackgroundColor(BG);
        bar.setPadding(dp(16), dp(8), dp(16), dp(14));
        bar.addView(nav);
        setScreen(c, bar);
    }

    // ---------- صوت جود (1.4): جمل الإملاء داخل البرنامج، وحزمة النصوص تُنزَّل مرة واحدة ----------
    private static final String AUDIO_PACK_URL =
            "https://github.com/soufazri-wq/arabic-levels/releases/latest/download/texts-audio.zip";
    private MediaPlayer player;
    private Button playingBtn;
    private String playingLabel;

    private void stopAudio() {
        if (player != null) {
            try { player.stop(); } catch (Throwable ignored) { }
            player.release(); player = null;
        }
        if (playingBtn != null && playingLabel != null) playingBtn.setText(playingLabel);
        playingBtn = null; playingLabel = null;
        if (tts != null) tts.stop();
    }

    private boolean startPlayer(MediaPlayer mp, Button btn, String idleLabel) {
        stopAudio();
        player = mp;
        playingBtn = btn; playingLabel = idleLabel;
        if (btn != null) btn.setText("إِيقَافُ الصَّوْتِ");
        mp.setOnCompletionListener(m -> stopAudio());
        mp.setOnErrorListener((m, what, extra) -> { stopAudio(); return true; });
        try { mp.prepare(); mp.start(); return true; }
        catch (Throwable t) { stopAudio(); return false; }
    }

    private int dictationNumber() {
        int n = lessonIdx + 1;
        for (int i = 0; i < levelIdx; i++) n += Content.LEVELS[i].lessons.length;
        return n;
    }

    private void playDictation(String fallbackText) {
        if (player != null) { stopAudio(); return; }
        String asset = String.format(Locale.US, "audio/dictation-%02d.mp3", dictationNumber());
        try {
            // الأصل مضغوط داخل APK فلا يُفتح بوصف ملف؛ يُنسخ مرة إلى ذاكرة البرنامج
            File cached = new File(getCacheDir(),
                    String.format(Locale.US, "dictation-%02d.mp3", dictationNumber()));
            if (!cached.isFile() || cached.length() == 0) {
                java.io.InputStream in = getAssets().open(asset);
                java.io.FileOutputStream out = new java.io.FileOutputStream(cached);
                byte[] buf = new byte[16384]; int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                out.close(); in.close();
            }
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(cached.getAbsolutePath());
            if (startPlayer(mp, null, null)) return;
        } catch (Throwable ignored) { }
        speak(fallbackText);
    }

    private File audioDir() { return new File(getFilesDir(), "audio-texts"); }

    private boolean audioPackReady() {
        File dir = audioDir();
        return new File(dir, "text-01.mp3").isFile()
                && new File(dir, "text-50.mp3").isFile();
    }

    private void playTextAudio(int ti, Button btn) {
        if (player != null) { stopAudio(); return; }
        File f = new File(audioDir(), String.format(Locale.US, "text-%02d.mp3", ti + 1));
        if (!f.isFile()) { downloadAudioPack(() -> playTextAudio(ti, btn)); return; }
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(f.getAbsolutePath());
            if (!startPlayer(mp, btn, "اِسْتَمِعْ إِلَى النَّصِّ"))
                Toast.makeText(this, "تَعَذَّرَ تَشْغِيلُ الصَّوْتِ", Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "تَعَذَّرَ تَشْغِيلُ الصَّوْتِ", Toast.LENGTH_LONG).show();
        }
    }

    private void downloadAudioPack(final Runnable after) {
        if (dlDialog != null && dlDialog.isShowing()) return;
        LinearLayout c = column();
        c.setBackground(round(CARD, GOLD, 22));
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        TextView t = tv("جَارٍ تَنْزِيلُ صَوْتِ جُودٍ لِلنُّصُوصِ", 22, 0xFF8A5A00, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        dlPercent = tv("0%", 38, GOLD, true);
        dlPercent.setGravity(Gravity.CENTER);
        c.addView(dlPercent, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        dlBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dlBar.setMax(1000); dlBar.setProgress(0);
        c.addView(dlBar, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(14), 8));
        dlSize = tv("", 17, MUTED, false);
        dlSize.setGravity(Gravity.CENTER);
        c.addView(dlSize, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 8));
        TextView note = tv("مَرَّةً وَاحِدَةً فَقَطْ، وَبَعْدَهَا يَعْمَلُ الِاسْتِمَاعُ دُونَ إِنْتَرْنِتٍ.",
                16, MUTED, false);
        note.setGravity(Gravity.CENTER);
        c.addView(note, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        Button stop = bigButton("إِيقَافُ التَّنْزِيلِ", 0xFFE9DFC8, INK);
        dlCancel = new UpdateDownloader.CancelFlag();
        final UpdateDownloader.CancelFlag cancel = dlCancel;
        stop.setOnClickListener(x -> cancel.cancel());
        c.addView(stop, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        dlDialog = new AlertDialog.Builder(this).setView(c).create();
        dlDialog.setCancelable(false);
        dlDialog.setCanceledOnTouchOutside(false);
        dlDialog.show();
        if (dlDialog.getWindow() != null) {
            dlDialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dlDialog.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        new Thread(() -> {
            boolean ok = false;
            try {
                File dir = audioDir();
                if (!dir.exists()) dir.mkdirs();
                File part = new File(dir, "texts-audio.zip.part");
                File zip = new File(dir, "texts-audio.zip");
                UpdateDownloader.Result result = UpdateDownloader.downloadFile(
                        AUDIO_PACK_URL, part, zip,
                        (d, total) -> uiHandler.post(() -> {
                            int pct = UpdateDownloader.percent(d, total);
                            if (dlPercent != null) dlPercent.setText(pct + "%");
                            if (dlBar != null) dlBar.setProgress(pct * 10);
                            if (dlSize != null)
                                dlSize.setText(UpdateDownloader.formatProgress(d, total));
                        }), cancel);
                if (result.ok()) {
                    java.util.zip.ZipInputStream zin = new java.util.zip.ZipInputStream(
                            new java.io.FileInputStream(zip));
                    java.util.zip.ZipEntry e;
                    byte[] buf = new byte[16384];
                    int count = 0;
                    while ((e = zin.getNextEntry()) != null) {
                        String name = new File(e.getName()).getName();
                        if (!name.matches("text-\\d{2}\\.mp3")) continue;
                        java.io.FileOutputStream out = new java.io.FileOutputStream(
                                new File(dir, name));
                        int r;
                        while ((r = zin.read(buf)) > 0) out.write(buf, 0, r);
                        out.close(); count++;
                    }
                    zin.close();
                    zip.delete();
                    ok = count == Texts.TEXTS.length && audioPackReady();
                }
            } catch (Throwable ignored) { }
            final boolean done = ok;
            uiHandler.post(() -> {
                if (dlDialog != null) dlDialog.dismiss();
                if (isFinishing() || isDestroyed()) return;
                if (done) {
                    Toast.makeText(this, "تَمَّ تَنْزِيلُ صَوْتِ جُودٍ، اِسْتَمِعْ الْآنَ دُونَ إِنْتَرْنِتٍ",
                            Toast.LENGTH_LONG).show();
                    if (screen == 5) showTextsList();
                    if (after != null) after.run();
                } else if (cancel.isCancelled()) {
                    Toast.makeText(this, "أُوقِفَ التَّنْزِيلُ، وَسَيُسْتَأْنَفُ مِنْ حَيْثُ تَوَقَّفَ إِنْ حَاوَلْتَ مَرَّةً أُخْرَى",
                            Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "تَعَذَّرَ تَنْزِيلُ الصَّوْتِ؛ تَحَقَّقْ مِنَ الْإِنْتَرْنِتِ وَحَاوِلْ مَرَّةً أُخْرَى",
                            Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    // ---------- التحديث من الداخل (1.3): فحص update.json عند كل فتح ----------
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private boolean updateCheckedThisOpen = false;
    private AlertDialog updateDialog, dlDialog;
    private TextView dlPercent, dlSize;
    private ProgressBar dlBar;
    private UpdateDownloader.CancelFlag dlCancel;

    private int currentVersionCode() {
        try {
            android.content.pm.PackageInfo pi =
                    getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28
                    ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Throwable t) { return 0; }
    }

    private void maybeCheckUpdates() {
        if (updateCheckedThisOpen) return;
        updateCheckedThisOpen = true;
        new Thread(() -> {
            final UpdateChecker.Info info = UpdateChecker.fetch();
            if (UpdateChecker.isNewer(info, currentVersionCode()))
                uiHandler.post(() -> showUpdateCard(info));
        }).start();
    }

    private void checkUpdatesManually(final Button btn) {
        btn.setEnabled(false);
        btn.setText("جَارٍ فَحْصُ التَّحْدِيثَاتِ…");
        new Thread(() -> {
            final UpdateChecker.Info info = UpdateChecker.fetch();
            uiHandler.post(() -> {
                btn.setEnabled(true);
                btn.setText("فَحْصُ التَّحْدِيثَاتِ");
                if (info == null)
                    Toast.makeText(this, "تَعَذَّرَ فَحْصُ التَّحْدِيثَاتِ؛ تَحَقَّقْ مِنَ الْإِنْتَرْنِتِ وَحَاوِلْ مَرَّةً أُخْرَى",
                            Toast.LENGTH_LONG).show();
                else if (UpdateChecker.isNewer(info, currentVersionCode()))
                    showUpdateCard(info);
                else
                    Toast.makeText(this, "نُسْخَتُكَ هِيَ الْأَحْدَثُ، لَا تَحْدِيثَ جَدِيدًا",
                            Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void showUpdateCard(final UpdateChecker.Info info) {
        if (isFinishing() || isDestroyed()) return;
        if (updateDialog != null && updateDialog.isShowing()) return;
        LinearLayout c = column();
        c.setBackground(round(CARD, GOLD, 22));
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        TextView t = tv("تُوجَدُ نُسْخَةٌ جَدِيدَةٌ", 27, 0xFF0E6B5C, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        TextView v = tv("النُّسْخَةُ " + info.versionName, 20, GOLD, true);
        v.setGravity(Gravity.CENTER);
        c.addView(v);
        if (!info.notes.isEmpty()) {
            TextView n = tv(info.notes, 20, INK, false);
            c.addView(n, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 8));
        }
        TextView keep = tv("تَبْقَى نُجُومُكَ وَتَقَدُّمُكَ وَإِعْدَادَاتُكَ كَمَا هِيَ.",
                17, MUTED, false);
        keep.setGravity(Gravity.CENTER);
        c.addView(keep, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button now = bigButton("حَدِّثِ الْآنَ", 0xFF0E6B5C, Color.WHITE);
        now.setOnClickListener(x -> {
            if (updateDialog != null) updateDialog.dismiss();
            startUpdateDownload(info);
        });
        Button later = bigButton("لَاحِقًا", 0xFFE9DFC8, INK);
        later.setOnClickListener(x -> {
            if (updateDialog != null) updateDialog.dismiss();
        });
        row.addView(now, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMarginStart(dp(8));
        row.addView(later, lp2);
        c.addView(row, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        updateDialog = new AlertDialog.Builder(this).setView(c).create();
        updateDialog.show();
        if (updateDialog.getWindow() != null) {
            updateDialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            updateDialog.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void startUpdateDownload(final UpdateChecker.Info info) {
        if (dlDialog != null && dlDialog.isShowing()) return;
        LinearLayout c = column();
        c.setBackground(round(CARD, GOLD, 22));
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        TextView t = tv("جَارٍ تَنْزِيلُ النُّسْخَةِ الْجَدِيدَةِ " + info.versionName,
                22, 0xFF0E6B5C, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        dlPercent = tv("0%", 38, GOLD, true);
        dlPercent.setGravity(Gravity.CENTER);
        c.addView(dlPercent, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        dlBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dlBar.setMax(1000); dlBar.setProgress(0);
        c.addView(dlBar, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(14), 8));
        dlSize = tv(UpdateDownloader.formatProgress(0, info.apkSize), 17, MUTED, false);
        dlSize.setGravity(Gravity.CENTER);
        c.addView(dlSize, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 8));
        Button stop = bigButton("إِيقَافُ التَّنْزِيلِ", 0xFFE9DFC8, INK);
        stop.setOnClickListener(x -> { if (dlCancel != null) dlCancel.cancel(); });
        c.addView(stop, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        dlDialog = new AlertDialog.Builder(this).setView(c).create();
        dlDialog.setCancelable(false);
        dlDialog.setCanceledOnTouchOutside(false);
        dlDialog.show();
        if (dlDialog.getWindow() != null) {
            dlDialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dlDialog.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics().widthPixels * 0.9f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        File dir = UpdateFileProvider.updatesDir(this);
        final File dest = new File(dir, "update-" + info.versionCode + ".apk");
        final File part = new File(dir, "update-" + info.versionCode + ".apk.part");
        dlCancel = new UpdateDownloader.CancelFlag();
        final UpdateDownloader.CancelFlag cancel = dlCancel;
        new Thread(() -> {
            final UpdateDownloader.Result result = UpdateDownloader.download(
                    info.apkUrl, part, dest, info.apkSize, info.apkSha256,
                    (d, total) -> uiHandler.post(() -> {
                        int pct = UpdateDownloader.percent(d, total);
                        if (dlPercent != null) dlPercent.setText(pct + "%");
                        if (dlBar != null) dlBar.setProgress(pct * 10);
                        if (dlSize != null)
                            dlSize.setText(UpdateDownloader.formatProgress(d, total));
                    }), cancel);
            uiHandler.post(() -> {
                if (dlDialog != null) dlDialog.dismiss();
                if (isFinishing() || isDestroyed()) return;
                if (result.ok()) installUpdate(dest);
                else if (result.status == UpdateDownloader.Status.CANCELLED)
                    Toast.makeText(this, "أُوقِفَ التَّنْزِيلُ، وَسَيُسْتَأْنَفُ مِنْ حَيْثُ تَوَقَّفَ إِنْ حَاوَلْتَ مَرَّةً أُخْرَى",
                            Toast.LENGTH_LONG).show();
                else
                    Toast.makeText(this, "تَعَذَّرَ تَنْزِيلُ النُّسْخَةِ الْجَدِيدَةِ؛ تَحَقَّقْ مِنَ الْإِنْتَرْنِتِ وَحَاوِلْ مَرَّةً أُخْرَى",
                            Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private void installUpdate(File file) {
        try {
            if (Build.VERSION.SDK_INT >= 26
                    && !getPackageManager().canRequestPackageInstalls()) {
                Toast.makeText(this, "اِسْمَحْ لِلْبَرْنَامَجِ بِتَثْبِيتِ النُّسَخِ الْجَدِيدَةِ ثُمَّ اضْغَطْ «حَدِّثِ الْآنَ» مَرَّةً أُخْرَى",
                        Toast.LENGTH_LONG).show();
                startActivity(new Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
                return;
            }
            Uri uri = UpdateFileProvider.uriFor(file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, UpdateFileProvider.APK_MIME);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(this, "تَعَذَّرَ فَتْحُ شَاشَةِ التَّثْبِيتِ",
                    Toast.LENGTH_LONG).show();
        }
    }
}
