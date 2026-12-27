package com.krikbuzz.ai;

import java.util.regex.Pattern;

/** Fast local block list (English and Hinglish) that works with no API key. The LLM catches the rest. */
public final class AbuseFilter {
    private static final Pattern ABUSE = Pattern.compile(
            "\\b(f+u+c+k\\w*|fuk|fck\\w*|stfu|sh[i1]t(ty|head)?|bullsh[i1]t|b[i1]tch\\w*|bastards?|ass ?holes?|idiots?|"
            + "morons?|dickheads?|cunt\\w*|slut\\w*|whore\\w*|retard(ed)?|chut(iya|iye|ia)\\w*|madar ?ch[o0]d\\w*|"
            + "b(eh|h)en ?ch[o0]d\\w*|bh[o0]sd\\w*|bsdk|ga+ndu|harami\\w*|kamin[ae]y?|randi|kill your ?self|kys|"
            + "i( will|'ll) kill (you|u))\\b|(चूतिया|मादरचोद|बहनचोद|भोसड़ी|गांडू|हरामी|रंडी)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACED = Pattern.compile("\\b(?:\\p{L}[ .*_-]){2,}\\p{L}\\b");

    public static boolean matches(String text) {
        if (ABUSE.matcher(text).find()) return true;
        // undo "f u c k", "sh!t", "b1tch" and "fuuuuck"
        String s = text.toLowerCase().replaceAll("(?<=\\p{L})[@](?=\\p{L})", "a").replaceAll("(?<=\\p{L})[$](?=\\p{L})", "s")
                .replaceAll("(?<=\\p{L})[!1](?=\\p{L})", "i").replaceAll("(?<=\\p{L})0(?=\\p{L})", "o")
                .replaceAll("(\\p{L})\\1{2,}", "$1");
        s = SPACED.matcher(s).replaceAll(m -> m.group().replaceAll("[ .*_-]", ""));
        return ABUSE.matcher(s).find();
    }
}
