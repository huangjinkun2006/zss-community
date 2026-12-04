package com.kos.zss.lite.api;

import org.json.JSONArray;
import org.json.JSONObject;

/** JSON 容错工具：服务器字段类型不稳定，全部走这里（移植自原版） */
public final class J {
    private J() {}

    public static JSONObject obj(String s) {
        try { return new JSONObject(s == null ? "{}" : s); }
        catch (Exception e) { return new JSONObject(); }
    }

    /** 接受 JSONObject（可能为 null），保证返回非 null 对象 */
    public static JSONObject obj(JSONObject o) {
        return o == null ? new JSONObject() : o;
    }

    public static String str(JSONObject o, String k) {
        if (o == null) return "";
        Object v;
        try { v = o.opt(k); } catch (Exception e) { return ""; }
        if (v == null) return "";
        if (v instanceof String) return (String) v;
        if (v instanceof Double) {
            double d = (Double) v;
            if (d == Math.rint(d) && !Double.isInfinite(d)) return String.valueOf((long) d);
            return String.valueOf(d);
        }
        if (v instanceof Number) return v.toString();
        if (v instanceof Boolean) return ((Boolean) v) ? "1" : "0";
        return "";
    }

    public static int intOf(JSONObject o, String k) {
        String s = str(o, k);
        try { return Integer.parseInt(s); } catch (Exception ignored) {}
        try { return (int) Double.parseDouble(s); } catch (Exception ignored) {}
        return 0;
    }

    public static long longOf(JSONObject o, String k) {
        String s = str(o, k);
        try { return Long.parseLong(s); } catch (Exception ignored) {}
        try { return (long) Double.parseDouble(s); } catch (Exception ignored) {}
        return 0L;
    }

    public static double doubleOf(JSONObject o, String k) {
        try { return Double.parseDouble(str(o, k)); } catch (Exception ignored) {}
        return 0.0;
    }

    public static boolean bool(JSONObject o, String k) {
        if (o == null) return false;
        Object v;
        try { v = o.opt(k); } catch (Exception e) { return false; }
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).intValue() == 1;
        if (v instanceof String) {
            String s = (String) v;
            return s.equals("1") || s.equalsIgnoreCase("true");
        }
        return false;
    }

    public static JSONArray arr(JSONObject o, String k) {
        if (o == null) return new JSONArray();
        try { JSONArray a = o.optJSONArray(k); return a == null ? new JSONArray() : a; }
        catch (Exception e) { return new JSONArray(); }
    }

    public static JSONArray arr(String s) {
        try { return new JSONArray(s == null ? "[]" : s); }
        catch (Exception e) { return new JSONArray(); }
    }

    public static java.util.List<String> stringList(JSONArray a) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            Object v = a.opt(i);
            if (v instanceof String) out.add((String) v);
        }
        return out;
    }

    /** 整数数组容错解析（票数 / 已投索引等字段可能是数字或数字字符串） */
    public static java.util.List<Integer> intList(JSONArray a) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            Object v = a.opt(i);
            if (v instanceof Number) out.add(((Number) v).intValue());
            else if (v instanceof String) {
                try { out.add(Integer.parseInt(((String) v).trim())); } catch (Exception ignored) {}
            }
        }
        return out;
    }
}
