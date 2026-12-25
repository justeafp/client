package ro.exerenrzsampmobile.launcher.utils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class FaqLoader {

    public static class FaqItem {
        public final String category;
        public final String question;
        public final String answer;

        public FaqItem(String category, String question, String answer) {
            this.category = category == null ? "" : category;
            this.question = question == null ? "" : question;
            this.answer = answer == null ? "" : answer;
        }
    }

    private FaqLoader() {
    }

    public static List<FaqItem> parse(String json) {
        List<FaqItem> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray arr = root.optJSONArray("faqs");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String q = o.optString("question", "").trim();
                String a = o.optString("answer", "").trim();
                if (q.isEmpty() || a.isEmpty()) continue;
                out.add(new FaqItem(o.optString("category", ""), q, a));
            }
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
        return out;
    }
}
